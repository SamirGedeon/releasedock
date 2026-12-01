# Docker example

```sh
docker compose up --build
```

Open **http://localhost:8094**. The example persists H2 in the `release-data` volume and uses local HTTP cookies. No account or release is seeded. Removing that volume removes the local workspace data.

The Dockerfile builds the JAR with Maven/Java 21, then runs it in a Java 21 JRE image as a non-root application user. The native JAR and browser flow were tested; the Docker image has not been built in this environment.

For public hosting, configure HTTPS, set `COOKIE_SECURE=true`, protect/persist the database volume and choose a deliberate session/proxy/rate-limit design. No automatic deployment, shared session store or trusted forwarded-header override is provided.
