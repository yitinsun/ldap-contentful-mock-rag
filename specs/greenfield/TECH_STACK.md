# Technology stack

This is the only backend toolchain for v1. The file map is `.assets/SDD-Structure.txt`.

**Out of v1:** WebFlux, Spring Security, springdoc, actuator, Redis, the Contentful Java SDK, UnboundID, LangChain4j ONNX, JPA.

**Frontend:** `specs/frontend/TECH_STACK.md`. It is not a `backend/pom.xml` dependency.

## Versions

- Java 21
- Spring Boot **4.1.1** parent
- Spring AI BOM **2.0.1**
- JaCoCo **0.8.12**, line ratio at least **0.80** on everything except `AccessRagApplication` and `com.agenticai.accessrag.config.*`
- Module `backend/` artifact `access-rag-backend`

## Dependencies

- `spring-boot-starter-webmvc`
- `spring-boot-starter-jdbc`
- `spring-ai-starter-model-openai`
- `spring-ai-starter-vector-store-pgvector`
- `org.postgresql:postgresql` runtime
- `com.mysql:mysql-connector-j` runtime
- `spring-boot-starter-test` test

Do not pin starter versions apart from the Boot parent and the Spring AI BOM.

## Configuration

`backend/src/main/resources/application.yml`

- PostgreSQL: `jdbc:postgresql://localhost:5432/enterprise_db`, user `${PG_USER:admin}`, password `${PG_PASSWORD:secret}`
- MySQL: `jdbc:mysql://localhost:3307/ldap_directory`, user `${MYSQL_USER:sim}`, password `${MYSQL_PASSWORD:secret}`, `sslMode=DISABLED`
- Chat model `gpt-4o`, temperature `0`
- Embedding `text-embedding-3-small`
- pgvector HNSW, cosine, 1536 dimensions, `initialize-schema: true`
- `OPENAI_API_KEY` has no committed value

Port **3307** is required because the Windows `MySQL80` service owns 3306. The simulation container is `rag-mysql-sim`.

Never write `OPENAI_API_KEY`, `PG_PASSWORD`, or `MYSQL_PASSWORD` values into specs, the audit log, or metrics. The local simulation defaults above are the documented mock passwords, not production secrets.
