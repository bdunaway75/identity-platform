package io.github.blakedunaway.authserver.business.api.controller;

import io.github.blakedunaway.authserver.business.api.dto.request.AccountNameRequest;
import io.github.blakedunaway.authserver.business.api.dto.request.SignInMethodRequest;
import io.github.blakedunaway.authserver.business.model.enums.PlatformUserProvider;
import io.github.blakedunaway.authserver.business.model.user.PlatformUser;
import io.github.blakedunaway.authserver.business.service.AccountService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.server.ResponseStatusException;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;
import java.util.Map;

@RestController
@RequestMapping("/platform/api/account")
@PreAuthorize("hasRole('PLATFORM_USER')")
@RequiredArgsConstructor
public class AccountController {

    private final AccountService accounts;

    @GetMapping
    public Map<String, Object> account(@AuthenticationPrincipal final PlatformUser user) {
        return Map.of("email",
                      user.getEmail(),
                      "provider",
                      user.getProvider(),
                      "firstName",
                      user.getUserAttributes().getOrDefault("firstName", ""),
                      "lastName",
                      user.getUserAttributes().getOrDefault("lastName", ""));
    }

    @PatchMapping
    public void updateName(@AuthenticationPrincipal final PlatformUser user, @Valid @RequestBody final AccountNameRequest name) {
        accounts.updateName(user, name.firstName(), name.lastName());
    }

    @PostMapping("/sign-in")
    public ResponseEntity<Map<String, String>> changeSignIn(@AuthenticationPrincipal final PlatformUser user,
                                                            @Valid @RequestBody final SignInMethodRequest change,
                                                            final HttpServletRequest request,
                                                            final HttpServletResponse response) {
        try {
            if (change.provider() == PlatformUserProvider.INTERNAL) {
                accounts.switchToPassword(user, change.password(), change.confirmPassword());
                return ResponseEntity.noContent().build();
            }
            return ResponseEntity.ok(Map.of("url", accounts.beginGoogleChange(user, change.currentPassword(), request, response)));
        } catch (final ResponseStatusException failure) {
            return ResponseEntity.status(failure.getStatusCode()).body(Map.of("message", failure.getReason()));
        }
    }

}
