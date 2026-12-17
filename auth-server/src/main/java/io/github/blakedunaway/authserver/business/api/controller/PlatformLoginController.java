package io.github.blakedunaway.authserver.business.api.controller;

import io.github.blakedunaway.authserver.business.model.user.PlatformRegisterDto;
import io.github.blakedunaway.authserver.business.service.TwoFactorService;
import io.github.blakedunaway.authserver.business.service.TwoFactorService.PendingVerification;
import io.github.blakedunaway.authserver.business.validation.PlatformCredentialValidator;

import jakarta.validation.Valid;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Controller;
import org.springframework.ui.Model;
import org.springframework.validation.BindingResult;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.util.UriComponentsBuilder;

@RequiredArgsConstructor
@Controller
@RequestMapping("/platform")
@Slf4j
public class PlatformLoginController {

    private final TwoFactorService twoFactorService;

    private final PlatformCredentialValidator platformCredentialValidator;

    @GetMapping("/login")
    public String login(final Model model) {
        model.addAttribute("isPlatformFlow", true);
        return "login";
    }

    @GetMapping("/signUp")
    public String signUp(final Model model) {
        model.addAttribute("platformRegisterDto", new PlatformRegisterDto());
        return "signUp";
    }

    @PostMapping("/signUp")
    public String signUp(@Valid @ModelAttribute("platformRegisterDto") final PlatformRegisterDto platformRegisterDto,
                         final BindingResult bindingResult,
                         @RequestParam(defaultValue = "") final String confirmPassword) {
        platformCredentialValidator.validateForSignUp(platformRegisterDto, bindingResult);
        if (!StringUtils.equals(platformRegisterDto.getPassword(), confirmPassword)) {
            bindingResult.reject("validation.password.mismatch");
        }
        if (bindingResult.hasErrors()) {
            log.warn("Platform sign up validation failed for {}.", platformRegisterDto.getEmail());
            return "signUp";
        }
        final PendingVerification pendingVerification = twoFactorService.sendPlatformSignUpVerification(platformRegisterDto);
        return "redirect:" + UriComponentsBuilder.fromPath("/two-factor/pending")
                                                 .queryParam("session", pendingVerification.sessionId())
                                                 .queryParam("email", pendingVerification.emailAddress())
                                                 .queryParam("flow", "platform")
                                                 .build()
                                                 .encode()
                                                 .toUriString();
    }

}
