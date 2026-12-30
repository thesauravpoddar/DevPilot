# DevPilot

**Ask questions about a GitHub repository and get answers grounded in its source code.** DevPilot connects to GitHub, indexes code into a PostgreSQL/pgvector store, and uses retrieval-augmented generation (RAG) to stream answers with source citations.

## What it does

- Sign in with GitHub OAuth.
- Browse your repositories and choose one to index.
- Track indexing progress and status.
- Ask questions in a repository-scoped chat and receive streamed answers with code citations.
- Keep GitHub access tokens encrypted in the backend database.

## Architecture

| Component | Stack | Purpose |
| --- | --- | --- |
| Frontend | Next.js 16, React 19, TypeScript | Login, repository dashboard, and chat UI |
| Backend | Java 21, Spring Boot, Spring AI | OAuth, GitHub integration, indexing, retrieval, and chat API |
| Database | PostgreSQL 16 + pgvector | Application data and vector embeddings |
| AI | OpenAI chat and embedding models | Answer generation and code search embeddings |

<img width="1510" height="907" alt="image" src="https://github.com/user-attachments/assets/e5fe75cc-9b3e-473e-917a-6fa167da284a" />

## A complete flow of the application 
<img width="1283" height="885" alt="image" src="https://github.com/user-attachments/assets/9bd8852e-f0bd-4559-b60c-7d0867c584fc" />


## Requirements

- Java 21
- Node.js and npm
- Docker with Docker Compose
- GitHub OAuth App credentials
- OpenAI API key

## Run locally

### 1. Start PostgreSQL

From the repository root:

```bash
docker compose up -d postgres
```

Compose exposes PostgreSQL on `localhost:5433`. The default local database settings are in `compose.yaml` and `src/main/resources/application.properties`.

### 2. Configure backend environment

Set these variables in the shell where you will run the backend:

| Variable | Required | Description |
| --- | --- | --- |
| `GITHUB_CLIENT_ID` | Yes | Client ID from your GitHub OAuth App |
| `GITHUB_CLIENT_SECRET` | Yes | Client secret from your GitHub OAuth App |
| `OPENAI_API_KEY` | Yes | API key used for chat and embeddings |
| `FRONTEND_URL` | No | Frontend origin; defaults to `http://localhost:3000` |
| `CORS_ALLOWED_ORIGINS` | No | Comma-separated allowed frontend origins; defaults to `http://localhost:3000` |
| `TOKEN_ENCRYPTOR_PASSWORD` | Yes outside local development | Secret used to encrypt stored GitHub tokens; set a strong private value |
| `TOKEN_ENCRYPTOR_SALT` | Yes outside local development | Hex salt used by token encryption; use a private, stable value |

Create a GitHub OAuth App with this **Authorization callback URL**:

```text
http://localhost:8080/login/oauth2/code/github
```

Use your shell's environment variable syntax, for example in PowerShell:

```powershell
$env:GITHUB_CLIENT_ID="your-client-id"
$env:GITHUB_CLIENT_SECRET="your-client-secret"
$env:OPENAI_API_KEY="your-openai-api-key"
$env:TOKEN_ENCRYPTOR_PASSWORD="a-long-private-local-secret"
$env:TOKEN_ENCRYPTOR_SALT="0123456789abcdef"
```

The GitHub OAuth app needs access to the `read:user` and `repo` scopes requested by the application. Never commit real credentials or production encryption values.

### 3. Run the backend

From the repository root:

```bash
./mvnw spring-boot:run
```

On Windows PowerShell:

```powershell
.\mvnw.cmd spring-boot:run
```

The API runs at `http://localhost:8080`.

### 4. Run the frontend

In another terminal:

```bash
cd client
npm ci
npm run dev
```

Open `http://localhost:3000`. The frontend defaults to the backend at `http://localhost:8080`. To use a different API origin, set `NEXT_PUBLIC_API_URL` before starting the frontend.

## Typical workflow

1. Sign in with GitHub.
2. Select a repository from the dashboard.
3. Start indexing and wait for the status to show completion.
4. Open the repository chat and ask a code question.
5. Follow the citations to inspect the files used to form the answer.

## API overview

All `/api/**` endpoints require an authenticated GitHub session.

| Method | Endpoint | Purpose |
| --- | --- | --- |
| `GET` | `/api/auth/login-url` | Get the GitHub sign-in route |
| `GET` | `/api/auth/me` | Get the signed-in user |
| `POST` | `/api/auth/logout` | End the session |
| `GET` | `/api/repos?refresh=true` | Sync and list GitHub repositories (`refresh=false` uses stored data) |
| `GET` | `/api/repos/{id}` | Get a repository |
| `POST` | `/api/repos/{id}/index` | Start indexing a repository |
| `GET` | `/api/repos/{id}/status` | Get indexing status |
| `POST` | `/api/chat/sessions` | Create a chat session |
| `GET` | `/api/chat/sessions?repositoryId={id}` | List sessions for a repository |
| `GET` | `/api/chat/sessions/{sessionId}` | Get messages in a session |
| `POST` | `/api/chat/sessions/{sessionId}/messages` | Send a message and receive a streamed response |

## Project layout

```text
src/main/java/                 Spring Boot API and services
src/main/resources/            Backend configuration
src/test/                      Backend tests
client/                        Next.js frontend
compose.yaml                   Local PostgreSQL/pgvector service
Dockerfile                     Backend container build
```

## Development commands

```bash
# Backend tests
./mvnw test

# Frontend lint
cd client && npm run lint

# Frontend production build
cd client && npm run build
```

## Configuration notes

- PostgreSQL schema initialization and Hibernate schema updates are configured for local development. Review these settings before production use.
- `compose.yaml` starts the database only; run the backend and frontend separately using the commands above.
- The backend's OpenAI chat and embedding models are configured in `application.properties`.
- Keep all credentials in environment variables or a secrets manager, and use unique secrets in each environment.
