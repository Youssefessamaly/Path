package com.internplatform.pathconnect;

/** Deliberately does not include the representative's actual response text — this stays an
 *  in-app, structured exchange; the email is only a nudge to go look, same as any other
 *  "you have a new notification" transactional email. */
final class ConnectResponseEmailTemplate {

    private ConnectResponseEmailTemplate() {
    }

    static String plainText(String representativeDisplayName, String companyName) {
        return "PATH | PATH Connect response\n\n"
                + representativeDisplayName + " at " + companyName + " has responded to your PATH Connect request.\n\n"
                + "Open the PATH app and go to PATH Connect to see their response.\n\n"
                + "PATH Support | path.app.support@gmail.com";
    }

    static String html(String representativeDisplayName, String companyName) {
        return """
                <!doctype html>
                <html lang="en">
                <head>
                  <meta charset="UTF-8">
                  <meta name="viewport" content="width=device-width, initial-scale=1.0">
                  <title>PATH Connect response</title>
                </head>
                <body style="margin:0;padding:0;background-color:#FAF8F4;color:#16213A;font-family:Arial,Helvetica,sans-serif;">
                  <table role="presentation" cellpadding="0" cellspacing="0" border="0" width="100%" style="width:100%;background-color:#FAF8F4;">
                    <tr><td align="center" style="padding:32px 14px 36px;">
                      <table role="presentation" cellpadding="0" cellspacing="0" border="0" width="100%" style="width:100%;max-width:540px;">
                        <tr><td style="background-color:#0D4A43;border-radius:22px 22px 0 0;padding:27px 28px 26px;">
                          <span style="font-family:Arial,Helvetica,sans-serif;font-weight:800;font-size:27px;letter-spacing:2px;color:#FFFFFF;">PATH</span>
                          <span style="display:block;margin-top:8px;font-size:12px;letter-spacing:2px;color:#C7E8E2;font-weight:bold;">PATH CONNECT</span>
                        </td></tr>
                        <tr><td style="background-color:#FFFFFF;border:1px solid #E6E2D8;border-top:0;border-radius:0 0 22px 22px;padding:32px 24px 28px;">
                          <h1 style="margin:0 0 13px;font-size:24px;line-height:1.3;color:#16213A;font-weight:750;">You have a response</h1>
                          <p style="margin:0 0 20px;font-size:15px;line-height:1.7;color:#5B6472;">
                            {{REP_NAME}} at <strong>{{COMPANY_NAME}}</strong> has responded to your PATH Connect request.
                          </p>
                          <p style="margin:0 0 20px;font-size:15px;line-height:1.7;color:#5B6472;">
                            Open the PATH app and go to PATH Connect to see their response.
                          </p>
                        </td></tr>
                        <tr><td align="center" style="padding:23px 8px 0;">
                          <p style="margin:0;font-size:12px;line-height:1.6;color:#5B6472;">PATH Support | path.app.support@gmail.com</p>
                        </td></tr>
                      </table>
                    </td></tr>
                  </table>
                </body>
                </html>
                """.replace("{{REP_NAME}}", representativeDisplayName).replace("{{COMPANY_NAME}}", companyName);
    }
}
