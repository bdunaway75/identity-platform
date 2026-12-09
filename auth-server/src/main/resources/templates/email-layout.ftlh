<#macro email title heading buttonText buttonUrl notice="" supportEmail="">
<!DOCTYPE html>
<html lang="en">
<head>
    <meta charset="UTF-8">
    <meta name="viewport" content="width=device-width, initial-scale=1.0">
    <meta name="color-scheme" content="light">
    <meta name="supported-color-schemes" content="light">
    <title>${title}</title>
    <style>
        @media screen and (max-width: 520px) {
            .email-shell { padding: 18px 12px !important; }
            .email-card { padding: 30px 22px !important; }
            .email-title { font-size: 28px !important; line-height: 1.15 !important; }
            .email-button-wrap, .email-button { width: 100% !important; }
            .email-button { box-sizing: border-box !important; }
        }
    </style>
</head>
<body bgcolor="#f9f8fc" style="margin:0;padding:0;background-color:#f9f8fc;font-family:Arial,Helvetica,sans-serif;color:#25324b;">
<table role="presentation" width="100%" cellspacing="0" cellpadding="0" bgcolor="#f9f8fc" style="width:100%;border-collapse:collapse;background-color:#f9f8fc;">
    <tr>
        <td class="email-shell" align="center" bgcolor="#f9f8fc" style="padding:36px 16px;background-color:#f9f8fc;">
            <table role="presentation" width="100%" cellspacing="0" cellpadding="0" bgcolor="#ffffff" style="max-width:560px;border-collapse:separate;border-spacing:0;background-color:#ffffff;border:1px solid #e3e7ef;border-radius:20px;box-shadow:0 16px 48px rgba(64,47,103,0.08);">
                <tr>
                    <td height="56" bgcolor="#ffb4a2" style="height:56px;background-color:#ffb4a2;background-image:linear-gradient(110deg,#ffd5a8 0%,#ffb4a2 28%,#ee9db9 55%,#b6a0e8 78%,#9ca9ed 100%);border-radius:20px 20px 0 0;font-size:1px;line-height:1px;">&nbsp;</td>
                </tr>
                <tr>
                    <td class="email-card" bgcolor="#ffffff" style="padding:36px 40px;background-color:#ffffff;border-radius:0 0 20px 20px;text-align:center;">
                        <img src="cid:${logoContentId!"platformLogo"}" width="72" alt="Identity Platform"
                             style="display:block;width:72px;max-width:72px;height:auto;margin:0 auto 20px;border:0;outline:none;text-decoration:none;">
                        <p style="margin:0 0 12px;color:#635bdb;font-size:11px;line-height:1.5;font-weight:700;letter-spacing:1.5px;text-transform:uppercase;">Identity Platform</p>
                        <h1 class="email-title" style="margin:0;color:#25324b;font-size:30px;line-height:1.2;font-weight:700;letter-spacing:-0.8px;">
                            ${heading}
                        </h1>
                        <#nested>
                        <table class="email-button-wrap" role="presentation" align="center" cellspacing="0" cellpadding="0" style="margin:30px auto 26px;border-collapse:collapse;">
                            <tr>
                                <td align="center" bgcolor="#635bdb" style="border-radius:10px;">
                                    <a class="email-button" href="${buttonUrl}" target="_blank"
                                       style="display:inline-block;padding:14px 28px;min-width:168px;border-radius:10px;background:#635bdb;color:#ffffff;font-size:15px;font-weight:700;line-height:1.4;text-align:center;text-decoration:none;">
                                        ${buttonText}
                                    </a>
                                </td>
                            </tr>
                        </table>
                        <#if notice?has_content>
                            <p style="margin:0 auto;max-width:390px;color:#657189;font-size:14px;line-height:1.65;">${notice}</p>
                        </#if>
                        <table role="presentation" width="100%" cellspacing="0" cellpadding="0" style="margin:28px 0 22px;border-collapse:collapse;">
                            <tr><td style="height:1px;background:#e3e7ef;font-size:1px;line-height:1px;">&nbsp;</td></tr>
                        </table>
                        <#if supportEmail?has_content>
                            <p style="margin:0 auto 12px;max-width:430px;color:#657189;font-size:12px;line-height:1.7;">
                                Need help? Contact <a href="mailto:${supportEmail}" style="color:#635bdb;text-decoration:underline;">${supportEmail}</a>.
                            </p>
                        </#if>
                        <p style="margin:0 auto;max-width:430px;color:#657189;font-size:12px;line-height:1.7;word-break:break-word;">
                            Or paste this link into your browser:<br>
                            <a href="${buttonUrl}" target="_blank" style="color:#635bdb;text-decoration:underline;">${buttonUrl}</a>
                        </p>
                    </td>
                </tr>
            </table>
        </td>
    </tr>
</table>
</body>
</html>
</#macro>
