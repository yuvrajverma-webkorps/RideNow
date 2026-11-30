# Jenkins Setup for RideNow

This guide shows what Jenkins needs to run the project's `Jenkinsfile`. Jenkins can test the Java code and build the Docker images automatically. Publishing images and deploying the app are optional steps.

## What the pipeline does

```mermaid
flowchart LR
  A[Get project code] --> B[Run Java tests]
  B --> C[Build backend and website images]
  C --> D{Image scan enabled?}
  D -- Yes --> E[Scan with Trivy]
  D -- No --> F{Publish enabled?}
  E --> F
  F -- Yes --> G[Push images to registry]
  F -- No --> H[Finish]
  G --> I{Deploy enabled?}
  I -- Yes --> J[Start Compose app on deploy agent]
  I -- No --> H
  J --> K[Check API health]
```

The normal run only gets the code, runs the Java tests, and builds the two Docker images. Publishing, image scanning, and deploying are off unless you turn them on for a build.

## Jenkins agent requirements

The agent running the regular stages needs:

- Java 21
- Maven 3.9 or newer
- Docker Engine or Docker Desktop
- Docker Compose v2 (`docker compose`)
- Access to the project Git repository

In **Manage Jenkins → Tools**, add:

| Tool | Name to enter |
| --- | --- |
| JDK installation | `JDK21` |
| Maven installation | `Maven3` |

Those names must match the names in the Jenkinsfile.

Jenkins also needs these plugins: Pipeline, Git, JUnit, and Credentials Binding. The Git plugin allows Jenkins to check out this project. JUnit displays Java test results. Credentials Binding lets a build use stored secrets without putting them in the Jenkinsfile.

## Create the Jenkins job

1. In Jenkins, choose **New Item**.
2. Enter a job name and choose **Pipeline** (or create a Multibranch Pipeline for a Git repository).
3. Point the job at this repository.
4. Set the pipeline definition to **Pipeline script from SCM**, choose Git, and enter the repository URL and credentials if needed.
5. Set the script path to `Jenkinsfile`.
6. Save, then choose **Build Now**.

The Jenkins agent needs permission to use Docker. On Linux, add the Jenkins agent user to the Docker group or use an approved Docker runner setup. Restart the agent after changing its permissions. Do not expose the Docker socket to untrusted jobs; Docker access can give a build broad control over its host.

## Optional: publish images

Create a Jenkins credential:

1. Open **Manage Jenkins → Credentials**.
2. Add a **Username with password** credential.
3. Set its ID to `ridenow-registry`.
4. Use a Docker registry username and an access token/password with permission to push images.

When starting a build, set:

- `PUSH_IMAGES` to `true`.
- `DOCKER_REGISTRY` to the registry host, such as `docker.io`.
- `DOCKER_NAMESPACE` to your registry account or project.

Images are named `ridenow-api` and `ridenow-frontend`. Their tag is the Git commit ID, so each build has its own version. The Jenkinsfile does not push a moving `latest` tag.

## Optional: scan images

Install Trivy on the normal Jenkins agent, then set `RUN_IMAGE_SCAN` to `true`. The pipeline checks both images for HIGH and CRITICAL known security issues. The build fails if Trivy finds those issues. A first scan may take longer while Trivy downloads its vulnerability list.

## Optional: deploy with Docker Compose

Deployment runs only when you enable `DEPLOY`. It needs the images to be published first, so also enable `PUSH_IMAGES`.

Prepare a Jenkins agent with the label `ridenow-deploy`. That agent becomes the Docker host where RideNow runs. It needs Docker Compose v2, `curl`, and access to the image registry. For a demo on EC2, this can be a Jenkins agent installed on the EC2 server.

Add another Jenkins credential:

1. Make a server `.env` file using `.env.example` as a guide.
2. Set strong, unique values for `MYSQL_ROOT_PASSWORD`, `MYSQL_PASSWORD`, and `JWT_SECRET`. Add `ADMIN_BOOTSTRAP_EMAIL` and `ADMIN_BOOTSTRAP_PASSWORD` only if you want the first admin account.
3. Set `FRONTEND_PUBLISHED_PORT=80` if visitors should open the site on normal web port 80. Keep the API, MySQL, and Redis ports private.
4. In Jenkins Credentials, add the `.env` file as a **Secret file** with ID `ridenow-deploy-env`.

The deploy stage gives that secret file directly to Docker Compose. It does not copy the file into the project folder. It starts the new images and checks the API health endpoint. Make the EC2 security group allow website traffic (80, and 443 after HTTPS is configured) and allow SSH only from trusted addresses. Do not open MySQL, Redis, or the API port to the public internet.

The deploy stage does not set up HTTPS, backups, database migration rollback, or automatic app rollback. Treat it as a demo deployment, and make a database backup before deploying updates that matter.

## Where to see results

- Jenkins shows the result of each pipeline stage.
- Java test results appear under the build's **Test Results**.
- The JaCoCo coverage report and built Java JAR are saved as build artifacts when present.
- Docker images remain on the build agent after the job. The deploy agent downloads published images when deployment is enabled.

If a stage fails, open that stage's log in Jenkins. Check first that the matching tools are installed and that any required Jenkins credential IDs are correct.
