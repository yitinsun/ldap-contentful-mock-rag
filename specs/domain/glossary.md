# Glossary

Use these words in specs, the UI, and JSON. The file map is `.assets/SDD-Structure.txt`.

| Word | Meaning |
| --- | --- |
| Operational state | Rows in PostgreSQL `enterprise_db.users` and `app_permissions`. JSON source tag `postgresql`, data type `user_status`. |
| LDAP simulation | MySQL database `ldap_directory` on port 3307: people, organizational units, security groups, memberships. JSON source tag `ldap`, data type `directory_identity`. |
| Contentful simulation | MySQL database `contentful_cms` on port 3307: content types and entries. Published `accessPolicy` rows are the policy corpus. JSON source tag `contentful`, data type `access_policy`. |
| Store | `POST /api/records/*`. Writes a source database. Does not embed. |
| Index | `POST /api/rag/index`. Rebuilds the Spring AI pgvector table from the three stores. |
| Citation | `SOURCE \| Type: data_type`, for example `LDAP \| Type: directory_identity`. |
| Department filter | Optional chat field. When set, vector search keeps documents whose metadata `department` equals that value. |
