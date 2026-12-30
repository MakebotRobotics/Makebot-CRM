# Phase 9: connect Gmail and send one test email

Use a Gmail mailbox you control. Keep the Google client secret and encryption key in your private environment or secret store, not in source code. Keep the same encryption key across restarts. Changing or losing it makes existing encrypted tokens unreadable; those accounts will need to reconnect.

## Google setup

1. In Google Cloud, enable the Gmail API and configure the OAuth consent screen. If the app is in Testing, add the Google account you will connect as a test user.
2. Create a **Web application** OAuth client. Register this exact authorized redirect URI: `http://localhost:8080/api/v1/email-accounts/gmail/callback`.
3. Give the app access to only `openid`, `email`, and `https://www.googleapis.com/auth/gmail.send`. There is no Gmail inbox-reading permission.

## Run locally (Windows Command Prompt)

Keep the existing database, JWT, and administrator environment configuration. Set `GOOGLE_CLIENT_ID` and `GOOGLE_CLIENT_SECRET` from the Google Cloud OAuth client. Set `APP_TOKEN_ENC_KEY` to your private base64 value that decodes to 32 random bytes. If this is the first setup, create that key once with a secure random generator and save it in your private secret store before connecting any account.

In the backend Command Prompt:

```cmd
cd /d C:\makebot-crm
docker compose up -d postgres
set "GOOGLE_REDIRECT_URI=http://localhost:8080/api/v1/email-accounts/gmail/callback"
set "APP_FRONTEND_URL=http://localhost:4200"
cd backend
mvn.cmd spring-boot:run
```

In a separate Command Prompt:

```cmd
cd /d C:\makebot-crm\frontend
npm start -- --port 4200
```

If using a different frontend port, set `APP_FRONTEND_URL` to that exact origin and restart the backend. Google still calls the backend URI on port 8080. Keep `localhost` consistent in both URLs during local testing.

## Test the real flow

1. Sign in as an administrator at [Email account](http://localhost:4200/settings/email). Select **Connect Gmail**, choose the test-user mailbox, and grant consent. Expect **Gmail connected** and a **Connected** badge.
2. Choose **Send test email**. Leave the address blank to send to the CRM administrator's address, or enter a single mailbox you control. Expect one email from the connected account, with subject **Makebot CRM — चाचणी ईमेल**. Check the Inbox and Spam folders.
3. Connect the same Gmail mailbox again. Expect the same account row, not a duplicate.
4. Sign in as Staff. Expect the address and status but no Connect, Disconnect, or Send test email buttons. Viewer cannot open the page.
5. As Administrator, select **Disconnect** on the test account and confirm. Expect **Revoked**. Sending remains unavailable until that mailbox is connected again.
6. To verify the disabled state, start the backend without one of the Gmail variables in a test environment. The app starts normally; the email account page says **Gmail is not configured**.

Automated tests use mocked Google calls. They do not send Gmail messages or change the running local CRM database. When deploying behind a reverse proxy, do not log OAuth callback query strings or HTTP authorization headers and bodies.
