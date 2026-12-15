# Testing plan

The file map is `.assets/SDD-Structure.txt`.

From `backend/`, `mvn clean test` must pass. JaCoCo line coverage is at least 0.80. The check excludes `AccessRagApplication` and `com.agenticai.accessrag.config.*` because those classes only build pools and the chat client. Do not lower the bar. Do not add `@Disabled` or `@Ignore`.

Tests use Mockito and do not call OpenAI, PostgreSQL, or MySQL.

| Test | Proves |
| --- | --- |
| `RecordStoreServiceTest` | Validation messages and that a save returns the stored shape |
| `RagPipelineServiceTest` | Profile, identity, and policy text, plus chunk counts |
| `GroundedChatServiceTest` | Blank message, citation tag, rejected department filter |
| `RagControllerTest` | Chat reply, model failure wrapper, index report |
| `ApiExceptionHandlerTest` | 400 and both 503 error strings |

Maximum three repair retries after a red suite, then stop.
