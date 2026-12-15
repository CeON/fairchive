/*
 * To change this license header, choose License Headers in Project Properties.
 * To change this template file, choose Tools | Templates
 * and open the template in the editor.
 */
package edu.harvard.iq.dataverse;

import static java.util.logging.Level.SEVERE;
import static org.apache.commons.lang3.StringUtils.isNotEmpty;

import java.io.IOException;
import java.io.Serializable;
import java.io.UnsupportedEncodingException;
import java.net.URLEncoder;
import java.util.Map;
import java.util.Set;
import java.util.logging.Level;
import java.util.logging.Logger;
import java.util.regex.Pattern;

import javax.faces.context.FacesContext;
import javax.inject.Inject;
import javax.inject.Named;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import org.omnifaces.cdi.ViewScoped;

import com.google.common.collect.Sets;

/**
 * @author gdurand
 */
@SuppressWarnings("serial")
@ViewScoped
@Named
public class NavigationWrapper implements Serializable {
	
    /**
     * to regenerate the query string, we need to use the parameter map; however this can contain internal POST parameters
     * that we don't want, so we filter through a list of paramters we do allow
     * @todo verify what needs to be in this list of available parameters (for example do we want to repeat searches when you login?
     */
    private static final Set<String> ACCEPTABLE_REDIRECT_PARAMS = Sets.newHashSet(
            "id", "alias", "version", "ownerId", "persistentId", "versionId", "datasetId",
            "selectedFileIds", "mode", "dataverseId", "fileId", "datasetVersionId", "guestbookId",
            "q", "types", "sort", "order");
    
    private final static Pattern filterQueryPattern = Pattern.compile("fq[0-9]+");

    @Inject
    DataverseSession session;

    String redirectPage;


    public String getRedirectPage() {
        return isNotEmpty(getPageFromContext()) 
        		? "?redirectPage=".concat(getPageFromContext()) 
        		: "";
    }

    public String getPageFromContext() {
        if (this.redirectPage == null) {
            final StringBuilder redirectBuilder = new StringBuilder(200);

           final  HttpServletRequest reqest = (HttpServletRequest) FacesContext.
        		   getCurrentInstance().getExternalContext().getRequest();
           
            redirectBuilder.append(reqest.getServletPath());

            if (reqest.getParameterMap() != null) {
                final StringBuilder queryString = new StringBuilder(200);
                for (final Map.Entry<String, String[]> entry : reqest.getParameterMap().entrySet()) {
                    final String name = entry.getKey();
                    if (isAcceptableRedirectParam(name)) {
                        final String value = entry.getValue()[0];
                        queryString.append(queryString.length() == 0 ? '?' : '&').
                        	append(name).append('=').append(value != null ? value : "");
                    }
                }
                redirectBuilder.append(queryString);
            }

            try {
                this.redirectPage = URLEncoder.encode(redirectBuilder.toString(), "UTF-8");
            } catch (final UnsupportedEncodingException ex) {
                Logger.getLogger(DataverseHeaderFragment.class.getName()).log(SEVERE, null, ex);
                this.redirectPage = "";
            }
        }

        return this.redirectPage;
    }

    public String notAuthorized() {
        if (!session.isUserLoggedIn()) {
            return "/loginpage.xhtml".concat(getRedirectPage());
        } else {
            return sendError(HttpServletResponse.SC_FORBIDDEN);
        }
    }

    public String notFound() {
        return sendError(HttpServletResponse.SC_NOT_FOUND);
    }

    // -------------------- PRIVATE --------------------

    private String sendError(int errorCode) {
        FacesContext context = FacesContext.getCurrentInstance();
        try {
            context.getExternalContext().responseSendError(errorCode, null);
        } catch (IOException ex) {
            Logger.getLogger(PermissionsWrapper.class.getName()).log(Level.SEVERE, null, ex);
        }
        context.responseComplete();
        return "";
    }

    private static boolean isAcceptableRedirectParam(final String paramName) {
        return ACCEPTABLE_REDIRECT_PARAMS.contains(paramName) || 
        		isFilterQueryParam(paramName);
    }

    private static boolean isFilterQueryParam(final String paramName) {
        return filterQueryPattern.matcher(paramName).matches();
    }
}
