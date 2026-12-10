<#import "/email-layout.ftlh" as layout>
<@layout.email title="Verify your email" heading="Confirm your email"
               buttonText="Verify email" buttonUrl=verificationUrl
               notice="This link expires in 5 minutes. If this was not you, you can ignore this email.">
    <p style="margin:16px auto 0;max-width:410px;color:#657189;font-size:16px;line-height:1.65;">
        Verify <strong style="color:#25324b;overflow-wrap:anywhere;word-break:break-all;">${emailAddress}</strong> to finish creating your account.
    </p>
</@layout.email>
