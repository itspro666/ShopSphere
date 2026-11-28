package com.shopsphere.user.service;

import java.util.Locale;

/** Builds branded, email-client-friendly HTML for authentication messages. */
final class ShopSphereEmailTemplate {
    private ShopSphereEmailTemplate() { }

    static String otp(String otp, String purpose) {
        String heading;
        String intro;
        String safePurpose = purpose == null ? "verification" : purpose.toLowerCase(Locale.ROOT);
        if (safePurpose.contains("password")) {
            heading = "Reset your password";
            intro = "Use the verification code below to securely reset your ShopSphere password.";
        } else {
            heading = "You're almost there!";
            intro = "One step left to join ShopSphere. Enter this verification code to confirm your email address.";
        }
        return """
                <!doctype html>
                <html lang="en"><head><meta charset="UTF-8"><meta name="viewport" content="width=device-width,initial-scale=1"></head>
                <body style="margin:0;padding:0;background:#f5f2ef;font-family:Arial,Helvetica,sans-serif;color:#25212a;">
                  <table role="presentation" width="100%%" cellspacing="0" cellpadding="0" border="0" style="background:#f5f2ef;padding:32px 12px;">
                    <tr><td align="center">
                      <table role="presentation" width="600" cellspacing="0" cellpadding="0" border="0" style="width:100%%;max-width:600px;background:#ffffff;border-radius:14px;overflow:hidden;">
                        <tr><td align="center" style="padding:30px 24px 18px;background:#ffffff;">
                          <div style="font-size:27px;font-weight:700;letter-spacing:-1px;color:#54243b;">ShopSphere</div>
                          <div style="font-size:12px;color:#8a7780;margin-top:5px;">A better way to shop</div>
                        </td></tr>
                        <tr><td style="padding:18px 34px 8px;text-align:center;">
                          <h1 style="font-size:28px;line-height:1.25;margin:0 0 16px;color:#241b22;">%s</h1>
                          <p style="font-size:16px;line-height:1.65;color:#5f5960;margin:0;">%s</p>
                        </td></tr>
                        <tr><td align="center" style="padding:24px 30px 8px;">
                          <div style="background:#f0e7ec;border-radius:10px;padding:22px 12px;font-size:36px;line-height:1.2;font-weight:700;letter-spacing:8px;color:#54243b;">%s</div>
                          <p style="font-size:13px;color:#625b62;margin:12px 0 0;">This code expires in <strong>5 minutes</strong>.</p>
                        </td></tr>
                        <tr><td style="padding:24px 34px 30px;text-align:center;">
                          <p style="font-size:14px;line-height:1.6;color:#6d656c;margin:0;">For your security, never share this code with anyone. ShopSphere will never ask you to disclose it.</p>
                        </td></tr>
                        <tr><td style="padding:18px 24px;background:#faf8f9;text-align:center;border-top:1px solid #eee8eb;">
                          <p style="font-size:12px;line-height:1.6;color:#8a8288;margin:0;">You received this email because an action was requested for your ShopSphere account.<br>If you did not request this, you can safely ignore this email.</p>
                          <p style="font-size:12px;color:#8a8288;margin:10px 0 0;">© ShopSphere</p>
                        </td></tr>
                      </table>
                    </td></tr>
                  </table>
                </body></html>
                """.formatted(heading, intro, escapeHtml(otp));
    }

    static String subject(String purpose) {
        return purpose != null && purpose.toLowerCase(Locale.ROOT).contains("password")
                ? "ShopSphere – Password reset code" : "ShopSphere – Verify your email";
    }

    private static String escapeHtml(String value) {
        if (value == null) return "";
        return value.replace("&", "&amp;").replace("<", "&lt;")
                .replace(">", "&gt;").replace("\"", "&quot;").replace("'", "&#39;");
    }
}
