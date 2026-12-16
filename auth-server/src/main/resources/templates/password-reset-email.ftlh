<#import "/email-layout.ftlh" as layout>
<@layout.email title="Reset your password" heading="Reset your password"
               buttonText="Choose a new password" buttonUrl=resetUrl
               notice="If you didn't request this password reset, please ignore this email. Your password won't change.">
    <p style="margin:16px auto 0;max-width:410px;color:#657189;font-size:16px;line-height:1.65;">
        Use this link once to choose a new password. Complete your reset within <strong>${ttlMinutes} minutes</strong> of requesting it.
    </p>
</@layout.email>
