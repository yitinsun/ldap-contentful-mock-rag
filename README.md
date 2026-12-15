# ldap-contentful-mock-rag

Spring AI chatbot for enterprise access questions. PostgreSQL holds operational users and the pgvector index. MySQL 8 simulates LDAP and Contentful. Records are stored from the UI before anything is embedded.

Design notes live in `.assets/`. The binding spec map is `.assets/SDD-Structure.txt`.

## Run

PostgreSQL is `postgres-pgvector` on port 5432, database `enterprise_db`. MySQL is `rag-mysql-sim` on port 3307.

```powershell
docker start postgres-pgvector
docker start rag-mysql-sim
```

Copy `.env.example` to `.env` and set `OPENAI_API_KEY` there. `.env` is not committed. The backend reads it on startup. Database defaults stay in `.env.example`.

```powershell
cd backend
mvn spring-boot:run
```

```powershell
cd frontend
npm install
npm run dev
```

Open `http://localhost:5173`. Save records, index into pgvector, then ask.
