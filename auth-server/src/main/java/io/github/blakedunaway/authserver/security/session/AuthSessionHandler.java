package io.github.blakedunaway.authserver.security.session;

import io.github.blakedunaway.authserver.business.service.AccountService;
import io.github.blakedunaway.authserver.security.exception.PlatformProviderMismatchException;
import io.github.blakedunaway.authserver.util.AuthenticationUtility;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.AuthenticationException;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.core.context.SecurityContextHolderStrategy;
import org.springframework.security.web.authentication.AuthenticationFailureHandler;
import org.springframework.security.web.authentication.AuthenticationSuccessHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.stereotype.Component;

import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;

@RequiredArgsConstructor
@Component
public class AuthSessionHandler {

    private final SecurityContextHolderStrategy securityContextHolderStrategy;

    private final SecurityContextRepository securityContextRepository;

    private final AuthenticationSuccessHandler authenticationSuccessHandler;

    private final AuthenticationFailureHandler authenticationFailureHandler;

    private final AccountService accounts;

    @Value("${auth-server.frontend.origin}")
    private String frontend;

    public void successfulAuthentication(final HttpServletRequest request,
                                         final HttpServletResponse response,
                                         final Authentication authResult) throws ServletException, IOException {
        storeSecurityContext(request, response, authResult);
        authenticationSuccessHandler.onAuthenticationSuccess(request, response, authResult);

    }

    public void unsuccessfulAuthentication(final HttpServletRequest request,
                                           final HttpServletResponse response,
                                           final AuthenticationException failed) throws ServletException, IOException {
        securityContextHolderStrategy.clearContext();
        authenticationFailureHandler.onAuthenticationFailure(request, response, failed);
    }

    public void successfulGoogleAuthentication(final HttpServletRequest request,
                                               final HttpServletResponse response,
                                               final Authentication google) throws ServletException, IOException {
        // Only the local principal belongs in the platform session and authorization cache.
        final UsernamePasswordAuthenticationToken local =
                UsernamePasswordAuthenticationToken.authenticated(google.getName(),
                                                                  null,
                                                                  google.getAuthorities());
        // Account sign-in changes are sent to google with sign-in changes in their session,
        // when they authenticate with Google and use our callback, we need to redirect them back to the
        // appropriate endpoint and clear that change in the session
        if (accounts.isChange(request)) {
            accounts.clearChange(request);
            storeSecurityContext(request, response, local);
            response.sendRedirect(frontend + "/account?signIn=updated");
            return;
        }
        successfulAuthentication(request, response, local);
    }

    public void unsuccessfulGoogleAuthentication(final HttpServletRequest request,
                                                 final HttpServletResponse response,
                                                 final AuthenticationException failure) throws IOException {
        if (accounts.isChange(request)) {
            accounts.clearChange(request);
            response.sendRedirect(frontend + "/account?signIn=failed");
            return;
        }
        final String message = failure instanceof PlatformProviderMismatchException
                               ? failure.getMessage()
                               : "Sign-in failed. Please try again.";
        response.sendRedirect(AuthenticationUtility.buildPlatformLoginErrorRedirect(message));
    }

    public void storeSecurityContext(final HttpServletRequest request, final HttpServletResponse response, final Authentication authResult) {
        final SecurityContext context = securityContextHolderStrategy.createEmptyContext();
        context.setAuthentication(authResult);
        SecurityContextHolder.setContext(context);
        securityContextRepository.saveContext(context, request, response);
    }

}
