package edu.harvard.iq.dataverse.api.filters;

import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.BlockedApiEndpoints;
import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.BlockedApiKey;
import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.BlockedApiPolicy;
import static java.util.logging.Level.WARNING;
import static java.util.logging.Logger.getLogger;
import static javax.servlet.http.HttpServletResponse.SC_SERVICE_UNAVAILABLE;
import static org.apache.commons.lang3.StringUtils.isNotEmpty;

import java.io.IOException;
import java.util.Map;
import java.util.Set;
import java.util.TreeMap;
import java.util.TreeSet;
import java.util.logging.Level;
import java.util.logging.Logger;

import javax.inject.Inject;
import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.ServletException;
import javax.servlet.ServletRequest;
import javax.servlet.ServletResponse;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import edu.harvard.iq.dataverse.engine.command.DataverseRequest;
import edu.harvard.iq.dataverse.settings.SettingsServiceBean;

/**
 * A web filter to block API administration calls.
 *
 * @author michael
 */
public class ApiBlockingFilter implements javax.servlet.Filter {
	
    private static final Logger logger = getLogger(ApiBlockingFilter.class.getName());

    @Inject
    protected SettingsServiceBean settings;

    private final Set<String> blockedApiEndpoints = new TreeSet<>();
    private String lastEndpointList;
    private final Map<String, BlockPolicy> policies = new TreeMap<>();

    interface BlockPolicy {
        void doBlock(ServletRequest request, ServletResponse response, 
        		FilterChain chain) throws IOException, ServletException;
    }

    /**
     * A policy that allows all requests.
     */
    private static void allow(final ServletRequest request,
    		final ServletResponse response, final FilterChain chain) 
    		throws IOException, ServletException {
    	
            chain.doFilter(request, response);
    }

    /**
     * A policy that drops blocked requests.
     */
    private static void drop(final ServletRequest request, 
    		final ServletResponse response, final FilterChain chain) 
    		throws IOException, ServletException {
    	
        block(response, "{ status:\"error\", message:\"Endpoint blocked. Please contact administrator\"}");
    }

    /**
     * Allow only from localhost.
     */
    private static void localhostOnly(final ServletRequest request, 
    		final ServletResponse response, final FilterChain chain) 
    		throws IOException, ServletException {
    	
        if (isFromLocalhost(request)) {
            chain.doFilter(request, response);
        } else {
            block(response, "{ status:\"error\", message:\"Endpoint available from localhost only. Please contact administrator\"}");
        }
    }
    
    private static boolean isFromLocalhost(final ServletRequest request) {
    	return new DataverseRequest(null, (HttpServletRequest) request).
    			getSourceAddress().isLocalhost();
    }

    /**
     * Allow only for requests that have the {@link #UNBLOCK_KEY_QUERYPARAM} param with
     * value from {@link SettingsServiceBean.Key.BlockedApiKey}
     */
    private void unblockKey(final ServletRequest request, 
    		final ServletResponse response, final FilterChain chain) 
    		throws IOException, ServletException {
    	
        if (validKeyProvidedIn(request)) {
            chain.doFilter(request, response);
        } else {        
            block(response, "{ status:\"error\", message:\"Endpoint available using API key only. Please contact administrator\"}");
        }
    }
    
    private boolean validKeyProvidedIn(final ServletRequest request) {
    	 final String key = this.settings.getValueForKey(BlockedApiKey);
         return isNotEmpty(key) && key.equals(request.getParameter("unblock-key"));
    }
    
    private static void block(final ServletResponse response, final String message) 
    		throws IOException {
    	final HttpServletResponse httpResponse = (HttpServletResponse) response;
        httpResponse.getWriter().println(message);
        httpResponse.setStatus(SC_SERVICE_UNAVAILABLE);
        httpResponse.setContentType("application/json");
    }

    @Override
    public void init(final FilterConfig chain) throws ServletException {
        updateBlockedPoints();
        this.policies.put("allow", ApiBlockingFilter::allow);
        this.policies.put("drop", ApiBlockingFilter::drop);
        this.policies.put("localhost-only", ApiBlockingFilter::localhostOnly);
        this.policies.put("unblock-key", this::unblockKey);
    }

    private void updateBlockedPoints() {
        this.blockedApiEndpoints.clear();
        final String endpointList = this.settings.getValueForKey(BlockedApiEndpoints);
        for (final String endpoint : endpointList.split(",")) {
            String endpointPrefix = canonize(endpoint);
            if (!endpointPrefix.isEmpty()) {
                endpointPrefix = endpointPrefix + '/';
                logger.log(Level.INFO, "Blocking API endpoint: {0}", endpointPrefix);
                this.blockedApiEndpoints.add(endpointPrefix);
            }
        }
        this.lastEndpointList = endpointList;
    }

    @Override
    public void doFilter(final ServletRequest request, 
    		final ServletResponse response, final FilterChain chain) 
    		throws IOException, ServletException {

        final HttpServletRequest hsr = (HttpServletRequest) request;
        final String requestURI = hsr.getRequestURI();

        // Reject matrix parameters to prevent discrepancies between servlet
        // filter path matching and Jersey resource matching, which could
        // otherwise allow bypassing API endpoint blocking.
        if (containsMatrixParameters(requestURI)) {
            rejectMatrixParameters(response);
            return;
        }

        final String endpointList = this.settings.getValueForKey(BlockedApiEndpoints);
        if (!endpointList.equals(this.lastEndpointList)) {
            updateBlockedPoints();
        }

        final String apiEndpoint = canonize(requestURI.substring(hsr.getServletPath().length()));
        for (final String prefix : this.blockedApiEndpoints) {
            if (apiEndpoint.startsWith(prefix)) {
                getBlockPolicy().doBlock(request, response, chain);
                return;
            }
        }
        chain.doFilter(request, response);
    }

    @Override
    public void destroy() {
    }

    private BlockPolicy getBlockPolicy() {
        final String blockPolicyName = this.settings.getValueForKey(BlockedApiPolicy);
        final BlockPolicy policy = this.policies.get(blockPolicyName.trim());
        if (policy != null) {
            return policy;
        } else {
            logger.log(WARNING, "Undefined block policy '{0}'. Available policies are {1}",
                       new Object[]{blockPolicyName, this.policies.keySet()});
            return ApiBlockingFilter::allow;
        }
    }

    /**
     * Creates a canonical representation of {@code in}: trimmed spaces and slashes
     *
     * @param in the raw string
     * @return {@code in} with no trailing and leading spaces and slashes.
     */
    private static String canonize(String in) {
        in = in.trim();
        if (in.startsWith("/")) {
            in = in.substring(1);
        }
        if (in.endsWith("/")) {
            in = in.substring(0, in.length() - 1);
        }
        return in;
    }

    private static boolean containsMatrixParameters(final String requestURI) {
        return requestURI.indexOf(';') >= 0
                || requestURI.contains("%3B")
                || requestURI.contains("%3b");
    }

    private static void rejectMatrixParameters(final ServletResponse response)
            throws IOException {

        final HttpServletResponse httpResponse = (HttpServletResponse) response;
        httpResponse.setStatus(HttpServletResponse.SC_BAD_REQUEST);
        httpResponse.setContentType("application/json");
        httpResponse.setCharacterEncoding("UTF-8");
        httpResponse.getWriter().println(
                "{\"status\":\"error\", \"message\":\"Matrix parameters are not supported\"}");
    }
}
