package edu.harvard.iq.dataverse.api.filters;

import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.BlockedApiEndpoints;
import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.BlockedApiKey;
import static edu.harvard.iq.dataverse.settings.SettingsServiceBean.Key.BlockedApiPolicy;
import static javax.servlet.http.HttpServletResponse.SC_BAD_REQUEST;
import static javax.servlet.http.HttpServletResponse.SC_SERVICE_UNAVAILABLE;
import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.*;

import java.io.PrintWriter;
import java.io.StringWriter;

import javax.servlet.FilterChain;
import javax.servlet.FilterConfig;
import javax.servlet.http.HttpServletRequest;
import javax.servlet.http.HttpServletResponse;

import edu.harvard.iq.dataverse.settings.SettingsServiceBean;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ApiBlockingFilterTest {

    @Mock
    private SettingsServiceBean settings;

    @Mock
    private FilterConfig filterConfig;

    @Mock
    private FilterChain chain;

    @Mock
    private HttpServletRequest request;

    @Mock
    private HttpServletResponse response;

    @InjectMocks
    private ApiBlockingFilter filter;

    private StringWriter responseBody;


    @BeforeEach
    void setUp() throws Exception {
        when(settings.getValueForKey(BlockedApiEndpoints)).thenReturn("/admin");

        responseBody = new StringWriter();
        filter.init(filterConfig);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/admin;x/endpoint",
            "/api/v1/admin;/endpoint",
            "/api/v1/admin%3Bx/endpoint",
            "/api/v1/admin%3bx/endpoint",
            "/api/v1/admin/endpoint;x",
            "/api/v1/admin/endpoint%3Bx",
            "/api/v1/datasets;x",
            "/api/v1/datasets%3bx"
    })
    void rejectsRequestsContainingMatrixParameters(String requestURI) throws Exception {

        // given
        mockRequestURI(requestURI);
        mockResponseWriter();

        // when
        filter.doFilter(request, response, chain);

        // then
        verify(response).setStatus(SC_BAD_REQUEST);
        verify(response).setContentType("application/json");

        assertThat(responseBody.toString()).contains("Matrix parameters are not supported");

        verifyNoInteractions(chain);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "/api/v1/datasets",
            "/api/v1/datasets/123",
            "/api/v1/dataverses/root",
            "/api/v1/adminSomething/endpoint",
            "/api/v1/administration/endpoint"
    })
    void allowsRequestsToNonBlockedEndpoints(String requestURI) throws Exception {

        // given
        mockRequestURI(requestURI);
        mockServletPath();

        // when
        filter.doFilter(request, response, chain);

        // then
        verify(chain).doFilter(request, response);
        verifyNoInteractions(response);
    }

    @Test
    void blocksRequestToBlockedEndpointWhenPolicyIsDrop() throws Exception {

        // given
        mockRequestURI("/api/v1/admin/endpoint");
        mockServletPath();
        mockResponseWriter();

        when(settings.getValueForKey(BlockedApiPolicy)).thenReturn("drop");

        // when
        filter.doFilter(request, response, chain);

        // then
        verify(response).setStatus(SC_SERVICE_UNAVAILABLE);

        assertThat(responseBody.toString()).contains("Endpoint blocked");

        verifyNoInteractions(chain);
    }

    @Test
    void allowsRequestToBlockedEndpointWhenPolicyIsAllow() throws Exception {

        // given
        mockRequestURI("/api/v1/admin/endpoint");
        mockServletPath();

        when(settings.getValueForKey(BlockedApiPolicy)).thenReturn("allow");

        // when
        filter.doFilter(request, response, chain);

        // then
        verify(chain).doFilter(request, response);
        verifyNoInteractions(response);
    }

    @Test
    void allowsRequestWhenValidUnblockKeyIsProvided()
            throws Exception {

        // given
        mockRequestURI("/api/v1/admin/endpoint");
        mockServletPath();

        when(settings.getValueForKey(BlockedApiPolicy)).thenReturn("unblock-key");
        when(settings.getValueForKey(BlockedApiKey)).thenReturn("secret-key");
        when(request.getParameter("unblock-key")).thenReturn("secret-key");

        // when
        filter.doFilter(request, response, chain);

        // then
        verify(chain).doFilter(request, response);
        verifyNoInteractions(response);
    }

    @Test
    void blocksRequestWhenInvalidUnblockKeyIsProvided()
            throws Exception {

        // given
        mockRequestURI("/api/v1/admin/endpoint");
        mockServletPath();
        mockResponseWriter();

        when(settings.getValueForKey(BlockedApiPolicy)).thenReturn("unblock-key");
        when(settings.getValueForKey(BlockedApiKey)).thenReturn("secret-key");
        when(request.getParameter("unblock-key")).thenReturn("invalid-key");

        // when
        filter.doFilter(request, response, chain);

        // then
        verify(response).setStatus(SC_SERVICE_UNAVAILABLE);

        assertThat(responseBody.toString()).contains("Endpoint available using API key only");

        verifyNoInteractions(chain);
    }

    @Test
    void blocksRequestWhenUnblockKeyIsMissing()
            throws Exception {

        // given
        mockRequestURI("/api/v1/admin/endpoint");
        mockServletPath();
        mockResponseWriter();

        when(settings.getValueForKey(BlockedApiPolicy)).thenReturn("unblock-key");
        when(settings.getValueForKey(BlockedApiKey)).thenReturn("secret-key");

        // when
        filter.doFilter(request, response, chain);

        // then
        verify(response).setStatus(SC_SERVICE_UNAVAILABLE);
        verifyNoInteractions(chain);
    }

    @Test
    void updatesBlockedEndpointsWhenSettingsChange()
            throws Exception {

        // given
        mockRequestURI("/api/v1/datasets/123");
        mockServletPath();
        mockResponseWriter();

        when(settings.getValueForKey(BlockedApiEndpoints)).thenReturn("/admin,/datasets");
        when(settings.getValueForKey(BlockedApiPolicy)).thenReturn("drop");

        // when
        filter.doFilter(request, response, chain);

        // then
        verify(response).setStatus(SC_SERVICE_UNAVAILABLE);
        verifyNoInteractions(chain);
    }

    @Test
    void allowsPreviouslyBlockedEndpointWhenSettingsChange()
            throws Exception {

        // given
        mockRequestURI("/api/v1/admin/endpoint");
        mockServletPath();

        when(settings.getValueForKey(BlockedApiEndpoints)).thenReturn("/datasets");

        // when
        filter.doFilter(request, response, chain);

        // then
        verify(chain).doFilter(request, response);
        verifyNoInteractions(response);
    }

    @Test
    void allowsRequestFromLocalhostWhenPolicyIsLocalhostOnly() throws Exception {

        // given
        mockRequestURI("/api/v1/admin/endpoint");
        mockServletPath();

        when(settings.getValueForKey(BlockedApiPolicy)).thenReturn("localhost-only");
        when(request.getRemoteAddr()).thenReturn("127.0.0.1");

        // execute
        filter.doFilter(request, response, chain);

        // assert
        verify(chain).doFilter(request, response);
        verifyNoInteractions(response);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "8.8.8.8",
            "192.168.1.100",
            "10.0.0.1",
            "172.16.0.1",
            "0.0.0.0"
    })
    void blocksRequestFromRemoteAddressWhenPolicyIsLocalhostOnly(String remoteAddress) throws Exception {

        // given
        mockRequestURI("/api/v1/admin/endpoint");
        mockServletPath();
        mockResponseWriter();

        when(settings.getValueForKey(BlockedApiPolicy)).thenReturn("localhost-only");
        when(request.getRemoteAddr()).thenReturn(remoteAddress);

        // execute
        filter.doFilter(request, response, chain);

        // assert
        verify(response).setStatus(SC_SERVICE_UNAVAILABLE);
        verify(response).setContentType("application/json");

        assertThat(responseBody.toString()).contains("Endpoint available from localhost only");

        verifyNoInteractions(chain);
    }

    @Test
    void allowsRequestToNonBlockedEndpointRegardlessOfRemoteAddress() throws Exception {

        // given
        mockRequestURI("/api/v1/datasets/123");
        mockServletPath();

        // execute
        filter.doFilter(request, response, chain);

        // assert
        verify(chain).doFilter(request, response);
        verifyNoInteractions(response);

        verify(request, never()).getRemoteAddr();
        verify(settings, never()).getValueForKey(BlockedApiPolicy);
    }


    private void mockRequestURI(String requestURI) {
        when(request.getRequestURI()).thenReturn(requestURI);
    }

    private void mockServletPath() {
        when(request.getServletPath()).thenReturn("/api/v1");
    }

    private void mockResponseWriter() throws Exception {
        when(response.getWriter()).thenReturn(new PrintWriter(responseBody));
    }
}
