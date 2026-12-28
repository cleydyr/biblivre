# Biblivre

Biblioteca Livre Internacional - an open source library management system and OPAC: www.biblivre.org.br

## Build and deploy

There are basically two ways to build and deploy:
1. installing the dependencies manually in your system; and
2. using Docker and Docker Compose

2\. is the easiest way as it only requires setting up Docker and Docker Compose, while 1\. gives you more control over the system parts and also makes the database persistent by default. However 1\. is trickier to perform, revert the changes and start over when compared to 2\., so we will only provide instructions on how to generate the war file and build the initial database.

### Dependencies
To build and deploy it's necessary to have in your system
1. JDK (version 25 or newer)
1. Maven
1. Docker (optional, but required for testing and for using the developer, docker and docker-compose profiles)
1. Docker Compose (optional, but required for using the docker-compose profile)

If you're setting up the system manually, you'll also need as a minimum:
1. Tomcat (version 10 or newer)
1. PostgreSQL (version 11 or newer)

### Manual installation

#### Generating the WAR file
Run

```
mvn clean package
```

and it will produce the Biblivre6.war file as a result in the target folder. You'll use that WAR file to deploy the app to Tomcat.

#### Creating the initial database
```
sudo -u postgres psql < sql/createdatabase.sql
sudo -u postgres psql biblivre4 < sql/biblivre4.sql
```

#### Deploying the WAR file
Biblivre is meant to run on Tomcat's default (root) context. Remove Tomcat's own `webapps/ROOT` folder, then copy the generated Biblivre6.war file to the webapps folder inside the Tomcat installation as `ROOT.war`:

```
rm -rf $CATALINA_HOME/webapps/ROOT
cp target/Biblivre6.war $CATALINA_HOME/webapps/ROOT.war
```

Tomcat will deploy the application automatically to the root context, so after deploying you can access the application at http://localhost:8080/.

Biblivre also works under another context path (for example, keeping the file name `Biblivre6.war` deploys it at http://localhost:8080/Biblivre6). At the root context, any other application deployed on the same Tomcat (such as `/manager` or `/docs`) takes precedence over a library with the same name, so remove those or avoid giving a library their names.

The default user is admin. Its initial password is random and is written once to the server log, the first time Biblivre starts (look for `Initial password`). To choose it yourself, set `BIBLIVRE_INITIAL_ADMIN_PASSWORD` before that first start, and remove it after the first login. Biblivre asks for a new password on the first login, and nothing else works until you choose one.

### Docker Compose

#### Running Biblivre

After installing the dependencies, download or clone (using git) this repository. If you download the repository, extract the zip file to a known folder.

On the project root folder, run `mvn clean package -P docker-compose`.
It will take around 5 minutes, but it depends on the processing power of the computer and the available Internet bandwidth to download dependencies if needed. After all deploy process is done, you can access Biblivre at `http://localhost`.

The default user is admin. Its initial password is random and is written once to the server log, the first time Biblivre starts (look for `Initial password`). To choose it yourself, set `BIBLIVRE_INITIAL_ADMIN_PASSWORD` before that first start, and remove it after the first login. Biblivre asks for a new password on the first login, and nothing else works until you choose one.

#### Modifying and debugging Biblivre
The `developer` profile will activate the debug flag to allow you to debug Biblivre remotely. It will also execute the tests automatically (which requires Docker to be installed and running in your machine). If you'd like to skip the tests, you can add the `-Dmaven.test.skip=true` option to the `mvn` command (like in `mvn clean package -P developer -Dmaven.test.skip=true`). The `docker-compose` profile already maps the port 8000 to the host and adds the debug options to the Tomcat server that runs in the container.

#### Configurations

The following variables are used in Biblivre and can be set on the .env file:

* `APP_HTTP_HOST_PORT` (HTTP access port to Biblivre app; default: 8080)
* `APP_DEBUG_HOST_PORT` (debug port (JPDA); default: 8000)
* `POSTGRES_PASSWORD` (password for the database; default "abracadabra")
* `BIBLIVRE_INITIAL_ADMIN_PASSWORD` (password the admin starts with on a new installation; blank by default, which generates a random one)
* `POSTGRES_DB` (database name; default "biblivre4")
* `DATABASE_HOST_PORT` (database host port; default: 5432)
* `DATABASE_HOST_NAME` (database hostname; default: "database", which is also the hostname of the container that hosts PostgreSQL)

### Server configurations

By default, the library administrator can change the backup folder, the search result limit and the multi-library option. When you host Biblivre for other people, set `BIBLIVRE_CONFIGURATIONS_MANAGED=true` to leave them to the global administration only. See [docs/deployment-managed-configurations.md](docs/deployment-managed-configurations.md).

### Legacy reports

Dates and times printed on legacy PDF reports follow the server time zone. Set `BIBLIVRE_LEGACY_REPORTS_TIMEZONE` to an IANA time zone id, such as `America/Sao_Paulo`, to print them in that zone instead. Leave it empty to keep the server time zone. The same setting is `biblivre.legacy-reports.timezone`. Biblivre stops at startup when the value is not a time zone id.

### Reverse proxies

Biblivre trusts `X-Forwarded-For` only from the proxies listed in `BIBLIVRE_PROXY_TRUSTED` (loopback by default), and every proxy in front of it must append the client address to that header. See [docs/deployment-reverse-proxy.md](docs/deployment-reverse-proxy.md).

### Intelligent search (pgvector)

Intelligent (hybrid lexical + vector) search requires the PostgreSQL `vector` extension. Biblivre creates the extension and schema objects on startup once pgvector is installed on the database server.

For migrating an existing plain PostgreSQL deployment, see [docs/pgvector-migration.md](docs/pgvector-migration.md). For the full deployment-team tutorial (Compose + `.env`, embeddings, reindex, UI flag), see [docs/deployment-intelligent-search.md](docs/deployment-intelligent-search.md).
