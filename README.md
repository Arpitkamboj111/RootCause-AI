# RootCause AI

### AI-Powered Production Incident Investigation & Root Cause Analysis Platform

RootCause AI is an AI-powered incident investigation platform that collects application telemetry, detects errors, correlates incidents, and identifies potential root causes using Generative AI.

It helps developers understand why an application failed, what caused the failure, and how to fix it.

## Key Features

- **Telemetry Ingestion:** Collects application errors, logs, traces, and exception details.
- **Error Detection:** Identifies failed requests and application exceptions.
- **Incident Correlation:** Groups related errors into meaningful incidents.
- **AI-Powered Root Cause Analysis:** Uses Google Gemini AI to investigate incidents.
- **Suggested Fixes:** Generates actionable recommendations for resolving issues.
- **Historical Incident Context:** Uses previously analyzed incidents to improve investigation.
- **Interactive Dashboard:** Displays incidents, severity, analysis status, and investigation results.
- **OpenTelemetry Integration:** Supports instrumentation of external Spring Boot applications.

## Technology Stack

### Backend
- Java 17
- Spring Boot
- Spring Data JPA / Hibernate
- Spring Cloud OpenFeign
- Spring Security
- JWT Authentication
- Spring AI

### Frontend
- React
- JavaScript
- Vite
- HTML / CSS

### Database & AI
- PostgreSQL
- PGVector
- Google Gemini AI

### Monitoring & DevOps
- OpenTelemetry Java Agent
- OpenTelemetry Collector
- Docker
- Docker Compose
- Maven
- Git

## Architecture

```text
External Spring Boot Applications
              |
              v
    OpenTelemetry Java Agent
              |
              v
    OpenTelemetry Collector
              |
              v
       Telemetry Service
              |
              v
   Incident Correlation Service
              |
              v
       AI Analysis Service
              |
              v
        Google Gemini AI
              |
              v
      RootCause AI Dashboard
```

---

## Getting Started

Follow these steps to run RootCause AI on your local machine.

### 1. Prerequisites

Install the following tools:

- Git
- Docker Desktop
- Docker Compose
- PostgreSQL with PGVector extension
- Node.js and npm
- Java 17

### 2. Clone the Repository

```bash
git clone https://github.com/Arpitkamboj111/RootCause-AI.git

cd RootCause-AI
```

### 3. Configure Environment Variables

Create your local environment file:

```bash
cp .env.example .env
```

Configure the required values:

```env
GEMINI_API_KEY=your_gemini_api_key
INTERNAL_API_KEY=your_internal_api_key
OTLP_API_KEY=your_otlp_api_key
```

Use your own credentials. Never commit `.env` or API keys to GitHub.

### 4. Configure PostgreSQL

Make sure PostgreSQL is running on your machine.

Create the required databases:

```sql
CREATE DATABASE telemetryservice;
CREATE DATABASE rootcause_correlation_db;
CREATE DATABASE ai_analysis_db;
```

Enable the PGVector extension in the AI Analysis database:

```sql
CREATE EXTENSION IF NOT EXISTS vector;
```

Make sure your PostgreSQL credentials match the configuration in `docker-compose.yml`.

### 5. Start Backend Services and OTel Collector

From the RootCause AI project root, run:

```bash
docker compose up -d --build
```

This starts the configured backend microservices and OpenTelemetry Collector.

Check running containers:

```bash
docker compose ps
```

View logs:

```bash
docker compose logs -f
```

### 6. Start the React Frontend

Open a new terminal and navigate to the frontend directory:

```bash
cd rootcause-frontend
```

Install dependencies:

```bash
npm install
```

Start the development server:

```bash
npm run dev
```

Open the URL displayed in the terminal, usually:

```text
http://localhost:5173
```

Make sure the frontend API configuration points to the correct backend API Gateway URL.

### 7. Access Backend Services

| Service | Default URL |
|---|---|
| React Frontend | http://localhost:5173 |
| API Gateway | http://localhost:8010 |
| Telemetry Service | http://localhost:8091 |
| Incident Correlation Service | http://localhost:8092 |
| AI Analysis Service | http://localhost:8093 |
| OTel Collector | http://localhost:4318 |

### 8. Integrate Your Own Spring Boot Application

After starting RootCause AI, you can connect your own Spring Boot application.

1. Download the OpenTelemetry Java Agent JAR from:

   https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases

2. Configure the Java Agent in your Spring Boot application.

3. Set the service name and OTLP endpoint:

```text
-javaagent:/path/to/opentelemetry-javaagent.jar
-Dotel.service.name=my-springboot-service
-Dotel.exporter.otlp.protocol=http/protobuf
-Dotel.exporter.otlp.endpoint=http://ROOTCAUSE_HOST:4318
```

4. If both applications run on the same machine, use `localhost:4318`. Otherwise, configure a reachable and secured RootCause AI host address.

5. Restart your Spring Boot application and generate test errors.

6. Open the RootCause AI dashboard to view detected incidents and AI-generated analysis.

If your Spring Boot application runs through Docker Compose, mount the Java Agent JAR into the container and configure the JVM arguments using `JAVA_TOOL_OPTIONS`.

**Note:** Exception messages and stack traces depend on the telemetry emitted by the application. HTTP error status alone does not guarantee complete exception details.

### 9. Stop Services

Stop backend containers:

```bash
docker compose down
```

Stop the frontend development server using:

```text
Ctrl + C
```

**Important:** Backend and frontend run independently. Start both to use the complete RootCause AI dashboard.
# Integrating Your Own Spring Boot Project

Once RootCause AI is running, you can integrate your own Spring Boot application to monitor its errors and traces.


## Step 1: Download OpenTelemetry Java Agent

Download the OpenTelemetry Java Agent from its official GitHub releases:

https://github.com/open-telemetry/opentelemetry-java-instrumentation/releases

Download the Java Agent JAR and save it somewhere accessible on your machine.

For example:

```text
your-project/
└── otel-agent/
    └── opentelemetry-javaagent.jar
```

## Step 2: Configure OpenTelemetry in Your Spring Boot Project

If your Spring Boot application runs using Docker Compose, create a separate file:

```text
docker-compose.otel.yml
```

Example configuration:

```yaml
services:
  your-springboot-service:
    volumes:
      - ./otel-agent/opentelemetry-javaagent.jar:/otel/opentelemetry-javaagent.jar:ro

    environment:
      JAVA_TOOL_OPTIONS: >-
        -javaagent:/otel/opentelemetry-javaagent.jar
        -Dotel.service.name=my-springboot-service
        -Dotel.exporter.otlp.protocol=http/protobuf
        -Dotel.exporter.otlp.endpoint=http://ROOTCAUSE_HOST:4318
```

Replace:
- `your-springboot-service` with the actual service name in your Docker Compose.
- `my-springboot-service` with your application/service name.
- `ROOTCAUSE_HOST` with the reachable IP address or domain of the machine running RootCause AI.

If both applications are running on the same laptop, you can use:

```text
http://localhost:4318
```

If RootCause AI is running on another laptop or server, use its reachable network address. Remote connectivity and secure authentication must be configured before sending telemetry.

## Step 3: Start Your Spring Boot Application

Run your application with both Compose files:

```bash
docker compose \
  -f docker-compose.yml \
  -f docker-compose.otel.yml \
  up -d --build
```

The Java Agent will automatically instrument supported application operations and export telemetry to the configured OpenTelemetry Collector.

If your application runs directly from IntelliJ IDEA instead of Docker, configure the Java Agent and the same OpenTelemetry properties under:

**Run → Edit Configurations → VM Options**

## Step 4: Generate Application Errors

Run your Spring Boot application and test its APIs.

For example, trigger a test exception or an application error.

The OpenTelemetry Java Agent collects supported telemetry and sends it to the Collector.

## Step 5: View AI Analysis in RootCause AI

Open the RootCause AI dashboard and inspect the incoming incidents.

The platform processes supported error telemetry and can display:

- Application/service name
- Error severity
- Exception type
- Exception message
- Stack trace, when available
- Root cause analysis
- Supporting evidence
- Suggested fixes
- Analysis status

**Note:** Actual exception details depend on the instrumentation and telemetry signals emitted by the application. HTTP error status alone does not guarantee that a complete exception stack trace is available.

---

# Docker Commands

Start all configured services:

```bash
docker compose up -d
```

Build and start:

```bash
docker compose up -d --build
```

Stop services:

```bash
docker compose down
```

View logs:

```bash
docker compose logs -f
```

Check container status:

```bash
docker compose ps
```

Restart a service:

```bash
docker compose restart telemetry-service
```

---

# Security Considerations

- Keep all API keys and database credentials in environment variables.
- Use HTTPS for remote telemetry transmission.
- Protect telemetry ingestion endpoints with authentication.
- Use separate credentials for different projects.
- Restrict access to internal service endpoints.
- Avoid exposing PostgreSQL and internal APIs publicly.
- Do not commit `.env` files or sensitive credentials to GitHub.

# Future Enhancements

- Multi-project and multi-tenant support.
- Support for multiple programming languages.
- Advanced incident correlation.
- Automated incident remediation.
- Slack and email notifications.
- Production monitoring and alerting.
- Historical incident intelligence.

# Contributing

Contributions, suggestions, and improvements are welcome.

1. Fork the repository.
2. Create a feature branch.
3. Commit your changes.
4. Push the branch.
5. Open a Pull Request.

# License

Add your preferred open-source license here.

---

**RootCause AI — Turning application errors into actionable insights.**