package io.github.blakedunaway.authserver.business.api.controller;

import io.github.blakedunaway.authserver.business.model.user.PlatformRegisterDto;
import io.github.blakedunaway.authserver.business.service.PasswordResetService;
import io.github.blakedunaway.authserver.business.validation.PlatformCredentialValidator;
import io.github.blakedunaway.authserver.util.AuthenticationUtility;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.ModelAttribute;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;

@Controller
@RequestMapping("/platform")
@RequiredArgsConstructor
public class PasswordResetController {

    private final PasswordResetService passwordResetService;
    private final PlatformCredentialValidator validator;

    @GetMapping("/forgot-password")
    public String forgotPassword() {
        return "forgot-password";
    }

    @PostMapping("/forgot-password")
    public String requestReset(@RequestParam final String email, final Model model) {
        passwordResetService.requestReset(email);
        model.addAttribute("requested", true);
        model.addAttribute("ttlMinutes", passwordResetService.getTtlMinutes());
        return "forgot-password";
    }

    @GetMapping("/reset-password")
    public String resetForm(@RequestParam(defaultValue = "") final String code, final Model model) {
        if (code.isBlank() || !passwordResetService.isValid(code)) {
            return invalidLink(model);
        }
        model.addAttribute("code", code);
        model.addAttribute("ttlMinutes", passwordResetService.getTtlMinutes());
        return "reset-password";
    }

    @PostMapping("/reset-password")
    public String resetPassword(@RequestParam final String code,
                                @ModelAttribute("credentials") final PlatformRegisterDto credentials,
                                final BindingResult errors, @RequestParam final String confirmPassword, final Model model) {
        if (validator.validatePassword(credentials, errors) && !credentials.getPassword().equals(confirmPassword)) {
            errors.reject("validation.password.mismatch");
        }
        if (errors.hasErrors()) {
            return resetForm(code, model);
        }
        if (!passwordResetService.resetPassword(code, credentials.getPassword())) {
            return invalidLink(model);
        }
        return "redirect:" + AuthenticationUtility.buildPlatformLoginRedirect("Password updated. Sign in with your new password.");
    }

    private String invalidLink(final Model model) {
        model.addAttribute("invalidLink", true);
        return "forgot-password";
    }
}
