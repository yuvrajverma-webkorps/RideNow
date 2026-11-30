// RideNow CI/CD pipeline.
// Jenkins needs tools named JDK21 and Maven3, plus Docker and Docker Compose.
// Registry and deploy credentials are explained in docs/JENKINS_SETUP.md.

pipeline {
    agent any

    tools {
        jdk 'JDK21'
        maven 'Maven3'
    }

    options {
        timestamps()
        disableConcurrentBuilds()
        timeout(time: 45, unit: 'MINUTES')
        buildDiscarder(logRotator(numToKeepStr: '20'))
    }

    parameters {
        string(name: 'DOCKER_REGISTRY', defaultValue: 'docker.io', description: 'Docker registry host, for example docker.io or registry.example.com')
        string(name: 'DOCKER_NAMESPACE', defaultValue: 'your-dockerhub-username', description: 'Registry account or project name')
        booleanParam(name: 'PUSH_IMAGES', defaultValue: false, description: 'Sign in to the registry and publish the built images')
        booleanParam(name: 'RUN_IMAGE_SCAN', defaultValue: false, description: 'Scan images with Trivy (Trivy must be installed on the Jenkins agent)')
        booleanParam(name: 'DEPLOY', defaultValue: false, description: 'Deploy images to the configured ridenow-deploy Jenkins agent')
    }

    environment {
        API_IMAGE = ''
        FRONTEND_IMAGE = ''
        IMAGE_TAG = ''
    }

    stages {
        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Check tools and settings') {
            steps {
                script {
                    if (params.DEPLOY && !params.PUSH_IMAGES) {
                        error('Choose PUSH_IMAGES when DEPLOY is enabled. The deploy agent downloads the published images.')
                    }
                    if ((params.PUSH_IMAGES || params.DEPLOY) && params.DOCKER_NAMESPACE == 'your-dockerhub-username') {
                        error('Set DOCKER_NAMESPACE to your real Docker registry account or project.')
                    }
                    env.IMAGE_TAG = (env.GIT_COMMIT ?: env.BUILD_NUMBER).take(12)
                    env.API_IMAGE = "${params.DOCKER_REGISTRY}/${params.DOCKER_NAMESPACE}/ridenow-api:${env.IMAGE_TAG}"
                    env.FRONTEND_IMAGE = "${params.DOCKER_REGISTRY}/${params.DOCKER_NAMESPACE}/ridenow-frontend:${env.IMAGE_TAG}"
                }
                sh '''
                    set -eu
                    java -version
                    mvn --version
                    docker --version
                    docker compose version
                    test -f Dockerfile
                    test -f frontend/Dockerfile
                    test -f docker-compose.yaml
                '''
            }
        }

        stage('Test and package Java backend') {
            steps {
                sh 'mvn -B clean verify'
            }
            post {
                always {
                    junit allowEmptyResults: true, testResults: 'target/surefire-reports/*.xml'
                    archiveArtifacts allowEmptyArchive: true, artifacts: 'target/site/jacoco/**, target/*.jar'
                }
            }
        }

        stage('Build Docker images') {
            steps {
                sh '''
                    set -eu
                    docker build --pull -f Dockerfile -t "$API_IMAGE" .
                    docker build --pull -f frontend/Dockerfile -t "$FRONTEND_IMAGE" frontend
                '''
            }
        }

        stage('Scan Docker images') {
            when {
                beforeAgent true
                expression { params.RUN_IMAGE_SCAN }
            }
            steps {
                sh '''
                    set -eu
                    command -v trivy >/dev/null 2>&1 || {
                        echo 'Trivy is required when RUN_IMAGE_SCAN is selected.'
                        exit 1
                    }
                    trivy image --exit-code 1 --severity HIGH,CRITICAL "$API_IMAGE"
                    trivy image --exit-code 1 --severity HIGH,CRITICAL "$FRONTEND_IMAGE"
                '''
            }
        }

        stage('Publish Docker images') {
            when {
                beforeAgent true
                expression { params.PUSH_IMAGES }
            }
            steps {
                withCredentials([usernamePassword(
                    credentialsId: 'ridenow-registry',
                    usernameVariable: 'REGISTRY_USERNAME',
                    passwordVariable: 'REGISTRY_PASSWORD'
                )]) {
                    sh '''
                        set -eu
                        trap 'docker logout "$DOCKER_REGISTRY" >/dev/null 2>&1 || true' EXIT
                        printf '%s' "$REGISTRY_PASSWORD" | docker login "$DOCKER_REGISTRY" \
                            --username "$REGISTRY_USERNAME" --password-stdin
                        docker push "$API_IMAGE"
                        docker push "$FRONTEND_IMAGE"
                    '''
                }
            }
        }

        stage('Deploy with Docker Compose') {
            agent {
                label 'ridenow-deploy'
            }
            when {
                beforeAgent true
                expression { params.DEPLOY }
            }
            steps {
                checkout scm
                withCredentials([
                    usernamePassword(
                        credentialsId: 'ridenow-registry',
                        usernameVariable: 'REGISTRY_USERNAME',
                        passwordVariable: 'REGISTRY_PASSWORD'
                    ),
                    file(
                        credentialsId: 'ridenow-deploy-env',
                        variable: 'RIDENOW_ENV_FILE'
                    )
                ]) {
                    sh '''
                        set -eu
                        trap 'docker logout "$DOCKER_REGISTRY" >/dev/null 2>&1 || true' EXIT

                        printf '%s' "$REGISTRY_PASSWORD" | docker login "$DOCKER_REGISTRY" \
                            --username "$REGISTRY_USERNAME" --password-stdin

                        export RIDENOW_API_IMAGE="$API_IMAGE"
                        export RIDENOW_FRONTEND_IMAGE="$FRONTEND_IMAGE"
                        docker compose --env-file "$RIDENOW_ENV_FILE" config --quiet
                        docker compose --env-file "$RIDENOW_ENV_FILE" pull api frontend
                        docker compose --env-file "$RIDENOW_ENV_FILE" up -d --no-build --remove-orphans

                        API_PORT="$(sed -n 's/^API_PUBLISHED_PORT=//p' "$RIDENOW_ENV_FILE" | tail -n 1)"
                        API_PORT="${API_PORT:-8083}"
                        curl --fail --silent --show-error --retry 18 \
                            --retry-connrefused --retry-delay 5 \
                            "http://127.0.0.1:${API_PORT}/actuator/health"
                        echo
                    '''
                }
            }
        }
    }

    post {
        success {
            echo "RideNow pipeline completed. Image tag: ${IMAGE_TAG}"
        }
        failure {
            echo 'RideNow pipeline failed. Check the stage logs above to find the problem.'
        }
        always {
            deleteDir()
        }
    }
}
