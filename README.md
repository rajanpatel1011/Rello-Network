# Alumni Network

Alumni Network has been migrated from a Java Servlet/JSP application to Spring Boot 4 and Thymeleaf. All public, member/community, moderator, and administrator workflows run on Spring MVC and Thymeleaf; legacy servlet classes, JSP files, `web.xml`, and `WEB-INF` have been retired from the repository.

## Requirements

- Java 17 or newer
- Maven 3.6 or newer
- MySQL compatible with the existing schema

## Run locally

Without database environment variables, the app uses an in-memory H2 database and seeds the branch and pass-out-year options needed by the sign-up form. This data is reset when the app restarts. To use the full persistent legacy dataset, start MariaDB as described below.

The existing JDBC layer reads `DB_URL`, `DB_USERNAME`, and `DB_PASSWORD` environment variables, or the local `config/database.properties` file. To start a disposable local MariaDB and restore the included legacy data plus the Phase 1 verification schema, run:

```sh
docker compose up -d database
export DB_URL=jdbc:mysql://localhost:3307/aumninw
export DB_USERNAME=alumni_local
export DB_PASSWORD=alumni-local-only
```

The compose service mounts `src/database/aumninw.sql` and then applies the local email-verification and event-visibility compatibility patches on first initialization. Its development credentials are local-only; override them with `MYSQL_ROOT_PASSWORD`, `DB_USERNAME`, and `DB_PASSWORD` when needed. To discard and restore this disposable database, run `docker compose down -v` followed by `docker compose up -d database`.

For an already installed local MySQL or MariaDB, restore and patch a fresh local schema manually:

```sh
mysql -u root -p < src/database/aumninw.sql
mysql -u root -p aumninw < database/migrations/001-phase1-email-verification.sql
mysql -u root -p aumninw < database/migrations/002-phase3-event-visibility.sql
mysql -u root -p aumninw < database/migrations/003-admin-accounts.sql
mysql -u root -p aumninw < database/migrations/004-account-governance.sql
mysql -u root -p -e "CREATE USER IF NOT EXISTS 'alumni_local'@'localhost' IDENTIFIED BY 'choose-a-local-password'; GRANT ALL PRIVILEGES ON aumninw.* TO 'alumni_local'@'localhost';"
export DB_URL=jdbc:mysql://127.0.0.1:3306/aumninw
export DB_USERNAME=alumni_local
export DB_PASSWORD=choose-a-local-password
```

Replace the example password with a local-only value. If the `alumni_local` account already exists, update its password with `ALTER USER` as needed. Do not run the dump against a database whose existing data must be retained.

Registration verification, user-request approvals, and administrator support replies send mail through Spring Boot's `JavaMailSender`. For local or file-based configuration, copy `config/mail.properties.example` to `config/mail.properties` and set your SMTP host, port, credentials, TLS options, and optional `alumni.email.from` address. `config/mail.properties` is git-ignored; never commit real credentials. For environment-based deployments, `SPRING_MAIL_HOST`, `SPRING_MAIL_PORT`, `SPRING_MAIL_USERNAME`, `SPRING_MAIL_PASSWORD`, `EMAIL_FROM` (or `ALUMNI_EMAIL_FROM`), `SPRING_MAIL_SMTP_AUTH`, `SPRING_MAIL_SMTP_STARTTLS_ENABLE`, `SPRING_MAIL_SMTP_SSL_ENABLE`, `SPRING_MAIL_CONNECTION_TIMEOUT`, `SPRING_MAIL_TIMEOUT`, and `SPRING_MAIL_WRITE_TIMEOUT` remain supported and override defaults. When `alumni.email.from` is omitted, the sender defaults to `spring.mail.username`; email delivery fails explicitly when the sender address or mail service is unavailable. These settings are needed only to exercise actual email delivery.

Profile photos are stored outside the executable JAR. Set `PROFILE_UPLOAD_DIR` to a persistent writable directory in deployments; it defaults to `uploads/profile` relative to the application working directory. Uploaded photos must be valid JPEG or PNG images and are limited to 5 MB.

Gallery images and event posters use persistent on-disk storage. Set `GALLERY_UPLOAD_DIR` and `EVENT_UPLOAD_DIR` to writable directories; they default to `uploads/gallery` and `uploads/events` relative to the application working directory. Both image types must be valid JPEG or PNG and are limited to 5 MB.

Run the application with:

```sh
mvn spring-boot:run
```

The packaged application can be built with `mvn package` and started with `java -jar target/Alumni-Network-1.0.3.jar`. The server port defaults to 8080 and can be overridden with `SERVER_PORT`.

### Initial administrator

There is no public administrator sign-up. To create the first administrator locally, copy `config/admin-bootstrap.properties.example` to `config/admin-bootstrap.properties` and set `alumni.admin.bootstrap.username` and `alumni.admin.bootstrap.password`. The local file is git-ignored; never commit real credentials. For deployment, provide `ALUMNI_ADMIN_BOOTSTRAP_USERNAME` and `ALUMNI_ADMIN_BOOTSTRAP_PASSWORD` through the secret manager instead. The password must be 12-72 UTF-8 bytes. The app creates an administrator only when the `admin_accounts` table is empty, stores a BCrypt hash, and skips bootstrap once an account exists. Remove the bootstrap secrets after the account is created. The default in-memory H2 database is reset on restart, so use persistent storage or configure bootstrap credentials again when running with in-memory H2.

## Migration status

The migration from Servlet/JSP to Spring Boot 4 and Thymeleaf is complete. All member, moderator, and admin workflows are served by Spring MVC controllers and Thymeleaf templates. Legacy servlet classes, JSP files, `WEB-INF`, `web.xml`, and `META-INF` have been removed from the repository. Business objects and JDBC DAOs remain unchanged from the original application. The current Thymeleaf views are under `src/main/resources/templates`; static assets continue to be packaged from `WebContent`.

The restore migrations add the email verification fields expected by registration and the event visibility flag expected by event administration, both missing from the historical SQL dump. These are local compatibility patches; apply the equivalent event visibility schema migration in production before enabling the event visibility controls there.
