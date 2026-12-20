# DeskRelay API

Spring Boot, Java 17, Spring Security, BCrypt, JWT and Spring Data MongoDB provide the HTTP API for [DeskRelay](https://github.com/arsriv/jobcard-react-frontend). Developed by Arman Srivastava.

## Run locally

Use JDK 17, Maven and a local MongoDB instance. The following PowerShell example generates a development signing key for this process. Use a stable secret from a secret manager on a deployed service.

```powershell
$env:MONGO_URI = 'mongodb://127.0.0.1:27017'
$env:MONGO_DATABASE = 'deskrelay_dev'
$env:JWT_SECRET = [guid]::NewGuid().ToString('N') + [guid]::NewGuid().ToString('N')
$env:FRONTEND_URL = 'http://localhost:3000'
mvn spring-boot:run
```

The server listens on port 8080 by default. Use `GET /health` to check process availability. The health route does not query MongoDB. Spring reads environment variables. A standalone .env file is not loaded automatically.

## Authentication and demo

- Normal credentials use the existing User, Officer or Admin login routes. The API returns an access token and refresh token. Accounts and service requests retain their original MongoDB document structure.
- A signed-in Admin can create staff. For first-time setup, supply a private temporary `ADMIN_SIGNUP_KEY` or `OFFICER_SIGNUP_KEY` on the server and enter the matching key at signup. Remove the variable after onboarding. Never distribute either key in a frontend build.
- Password recovery uses Brevo over HTTPS. Set `BREVO_SENDER_EMAIL` and `BREVO_API_KEY` on the server. OTPs and reset tokens are short-lived, role-bound and held in memory.
- Set `DEMO_ENABLED=false` to deny new demo sessions. It defaults to true. The reserved visitor address and public passphrase are defined in DemoService and the UI's brand configuration. No seed account, real mailbox, privileged access or database migration is required.
- The normal User login path recognizes the reserved visitor and signs a distinct demo claim. Its only workspace authority is ROLE_DEMO. The UI still identifies it as User. It has no refresh token. GET and POST /api/demo/jobs, GET /api/demo/jobs/{id} and DELETE /api/demo/session operate only on that visitor's in-memory workspace. Production endpoints require different authorities.
- Each session has five synthetic records, room for ten new requests, an 8 KB serialized request limit, 60 job operations per minute and a 15-minute maximum lifetime. Logout requests immediate removal. Expired sessions are refused on access and purged every minute. Creation is capped at 15 attempts per remote address per minute, 1,000 tracked addresses and 250 concurrent sessions per instance.
- Keep the backend on one instance until OTP and demo state have a shared expiry-aware store. A restart clears both. At a reverse proxy, remote addresses may be shared. Configure trusted proxy handling and edge rate controls before scaling. Reject excessive body sizes at ingress as well.

## Verification and deployment

```sh
mvn test
mvn clean package
java -jar target/jobcard-management-1.0.0.jar
```

For all integration tests, start a disposable local MongoDB instance, then run `mvn test "-Dtest.mongo.port=27017"`. The integration suites create and remove uniquely named databases. They substitute the mail transport and do not send external mail. Without this property the two MongoDB tests are skipped.

Use the existing Dockerfile and [Render deployment guide](DEPLOYMENT.md). Preserve secrets, allowed origins, MongoDB settings and port configuration. Deploy this API before the matching frontend. Smoke-test a normal restricted account, staff permissions, the demo and a controlled email recovery before opening public traffic. No production release is performed by these instructions.

## Operational constraints

Email delivery and JWT secrets stay server-side. Request lists currently return full collections for the caller's scope. Directory totals use grouped queries. For large installations plan server pagination, indexes based on measured queries, shared revocation and an upgrade review for the retained Spring Boot version. Officer lookup uses the current account name for compatibility with existing assignments. Changing to immutable assignee IDs needs a separately planned data migration.
