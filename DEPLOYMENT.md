# Job Card Management — Render deployment

This source tree replaces the GitHub ZIP at commit `3b42cf7201c01e0f997804287946e4e041a0cf2d`. Java 17, Spring Boot 3.2.4, existing API routes and MongoDB collection names are retained. Build output is excluded.

## 1. Rotate exposed secrets first

The original uploaded archive includes a runnable JAR in `target/` whose embedded `BOOT-INF/classes/application.yml` contains literal default MongoDB credentials, a Gmail app password and a JWT signing secret. Treat them as exposed. Change/revoke all three; inspect the Git history and remove exposed artifacts from it as appropriate. Deleting `target/` in a new commit does not remove historical copies. Review database users and accounts for unauthorized changes. Do not reuse the old JWT signing secret. Existing users must log in again after deployment.

## 2. Update your GitHub repository

Extract the corrected ZIP. Copy its contents (including dotfiles) into your existing local Git clone, retaining the clone's `.git` folder. Remove any old `src/main/resources/application-prod.yml` you created from the earlier deployment-only instructions; it is no longer necessary and might override safe settings. Keep any private local configuration outside Git. Run these commands from your clone:

```sh
git rm -r --cached --ignore-unmatch target
git add Dockerfile render.yaml docker-compose.yml .dockerignore .gitignore .env.example pom.xml src DEPLOYMENT.md
git status
git diff --cached --stat
git commit -m "Fix Render deployment and backend security"
git push origin main
```

If an old tracked production config was deleted, ensure its deletion is included. Inspect staged changes for secrets before committing. Do not add `.env` or generated JARs.

## 3. Create Render service

Use https://dashboard.render.com/ → New → Web Service → connect your GitHub repository. Choose Docker, branch `main`, root directory blank, Dockerfile path `./Dockerfile`, Docker command blank, free instance if desired, health check path `/health`. Alternatively, create a new Blueprint using `render.yaml` (it includes environment prompts). For an existing service, set these settings in its dashboard instead. No separate Maven build/start commands are needed. Render must listen on `PORT`; the YAML supports that automatically.

Environment variables (enter secrets only in Render):

| Name | Value |
| --- | --- |
| MONGO_URI | Rotated Atlas connection URI, percent-encode special characters in the password |
| MONGO_DATABASE | `jobcard_db` (the original application database; change only if deliberately migrating) |
| JWT_SECRET | New cryptographically random secret, at least 32 UTF-8 bytes; 64 hex characters recommended |
| FRONTEND_URL | Exact browser origin, e.g. `https://your-app.vercel.app`, no path/trailing slash; comma-separated origins supported |
| BREVO_API_KEY | Brevo transactional API key, not SMTP password |
| BREVO_SENDER_EMAIL | Verified Brevo sender email address |
| PORT | `10000` on Render |
| ADMIN_SIGNUP_KEY | Optional strong, unique temporary key only for trusted operator provisioning; unset after use |

Atlas: create/rotate a database user with access to `jobcard_db`, allow your Render service's outbound IP ranges in Atlas Network Access, and ensure the URI is correct. Keep automatic index creation enabled by default. Existing conflicting indexes or duplicate values may require cleanup before startup. For local compile/start smoke tests without a database, `MONGO_AUTO_INDEX_CREATION=false` is supported, but do not use it to mask a database failure in production.

Generate random secrets locally (PowerShell):

```powershell
$bytes = New-Object byte[] 32
$rng = [System.Security.Cryptography.RandomNumberGenerator]::Create()
$rng.GetBytes($bytes)
([System.BitConverter]::ToString($bytes)).Replace('-', '').ToLowerInvariant()
$rng.Dispose()
```

## 4. Email setup

Render free web services block standard SMTP ports. The new backend uses Brevo HTTPS transactional email instead. Create a Brevo account, configure and verify a permitted sender/domain, create an API key with transactional email access, and enter the two Brevo variables in Render. If email is not configured, the rest of the backend can start, but password recovery returns HTTP 503 rather than falsely reporting that an OTP was sent. Provider quotas, sender verification and API restrictions apply. Old `SMTP_EMAIL` and `SMTP_PASSWORD` variables are no longer used.

## 5. API compatibility and required frontend changes

Existing job management and login endpoints remain the same. The signup response/token format is retained, but token claims now differentiate access vs refresh tokens. Existing tokens no longer work; clear browser storage and log in again. Refresh tokens are accepted only at `/api/auth/refresh-token`, and the user profile is reloaded from MongoDB during refresh. Access tokens expire after 15 minutes by default. There is no persistent refresh-token revocation/rotation tracking yet.

Password reset now requires proof that the email OTP was verified. Previously anyone could call reset-password directly. In the frontend:

1. `POST /api/auth/forgot-password?role=USER` with `{"email":"user@example.com"}`.
2. `POST /api/auth/verify-otp?role=USER` with `{"email":"user@example.com","otp":"123456"}`. The response is `{"success":true,"message":"OTP verified","data":{"resetToken":"..."}}`.
3. Store `response.data.data.resetToken` if using Axios (or `body.data.resetToken` if using fetch). Then send `POST /api/auth/reset-password?role=USER` with `{"email":"user@example.com","newPassword":"new-password","confirmPassword":"new-password","resetToken":"..."}`. Use the same role throughout (`USER`, `OFFICER`, `ADMIN`). The token expires after five minutes and is single-use. A new OTP request invalidates old reset authorization. OTPs are single-instance, in-memory; if Render restarts during recovery, request a new code. Do not persist reset tokens in browser storage. A 60-second resend cooldown and five verification attempts are applied per email/role.

Admin registration is no longer publicly accessible. Existing admins can log in and create other admins with a Bearer access token at `/api/auth/admin/signup`. If there is no trusted admin, temporarily set `ADMIN_SIGNUP_KEY` in Render, call the same endpoint from Postman with header `X-Admin-Signup-Key` set to that key, then remove the variable and redeploy. Never include this key in frontend code. The JSON fields are `empId`, `name`, `email`, `group`, `password`. Officer registration at `/api/auth/officer/signup` now requires an admin access token; admins can also use the existing `/api/admin/officers` endpoint. Public user registration remains enabled. Duplicate IDs are rejected rather than overwriting accounts. User-submitted jobs bind ownership to the authenticated principal. Officer names remain the legacy assignment identifier; duplicate names are rejected at application level, but migration to stable officer IDs would be more robust.

Point your frontend's backend base URL to the actual service URL Render gives you. If existing code appends `/api`, avoid adding `/api` twice. Redeploy the frontend with its actual framework's environment setting. Set the backend `FRONTEND_URL` to the deployed frontend origin.

## 6. Verify after deployment

Open `https://<your-service>.onrender.com/health` (expect `{"status":"UP"}`). This is a process-liveness check, not proof of Atlas connectivity. Test user signup/login, `/api/user/jobs` with Bearer access token, admin login and stats, officer assignment and status update, refresh, and the revised password reset flow against your actual Atlas and Brevo accounts. Inspect Render logs if startup fails. `mvn clean test` runs the included JUnit regression tests when Maven is installed. `mvn clean package` creates the runnable JAR; Docker runs it automatically.

## Verification performed on supplied source

- Compiled all main Java sources with `javac --release 17 -parameters` using the dependencies bundled in the original Spring Boot JAR, excluding unused mail dependencies for the final compile.
- Started the app with a local test port and a deliberately unavailable local MongoDB URI with auto-index creation disabled; `/health` returned HTTP 200, protected admin stats 401, public admin signup 403, missing reset token 400, bogus reset token 401, and allowed-origin CORS preflight 200.
- Ran a separate direct Java test harness against final compiled classes: access/refresh type separation, OTP role binding and single-use reset authorization passed using a stub email sender.
- Included equivalent JUnit regression tests for Docker/Maven builds. Maven and Docker were not available in this environment, so their build/test lifecycle was not executed here. Real Atlas data, email delivery, full frontend compatibility and actual Render deployment were not tested; no GitHub or Render account was modified.

## Further production hardening

The framework version is retained for a low-disruption deployment; update to a supported, patched Spring Boot release and run dependency/security checks before production use. Add persistent, globally rate-limited OTP and refresh-token storage; stronger account lifecycle and token revocation; migrate officer assignments from names to IDs; and verify the existing database's schema, indexes, password hashes and data access controls. The application is a deployment-ready candidate, not a certified production security audit.

References: https://render.com/docs/web-services ; https://render.com/docs/free ; https://render.com/docs/health-checks ; https://developers.brevo.com/docs/send-a-transactional-email
