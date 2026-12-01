// Secrets live in ~/server-monitoring-dashboard.env on the server, outside the
// workspace, so a fresh clone can't wipe them. The deploy fails if the file is
// missing rather than starting with default credentials.
def loadEnv = '''
    ENV_FILE="$HOME/server-monitoring-dashboard.env"
    if [ ! -f "$ENV_FILE" ]; then
        echo "Missing $ENV_FILE -- see .env.example" >&2
        exit 1
    fi
    set -a; . "$ENV_FILE"; set +a
'''

pipeline {
    agent {
        label 'home-server'
    }

    stages {

        stage('Checkout') {
            steps {
                checkout scm
            }
        }

        stage('Build Backend') {
            steps {
                dir('backend') {
                    sh './mvnw clean package -DskipTests'
                }
            }
        }

        stage('Test Backend') {
            steps {
                dir('backend') {
                    sh './mvnw test'
                }
            }
        }

        stage('Build Frontend') {
            steps {
                dir('frontend') {
                    sh 'npm install'
                    sh 'npm run build'
                }
            }
        }

        stage('Test Frontend') {
            // Uses the Chromium that `puppeteer` bundles (installed by `npm install`
            // above) instead of relying on a system Chrome/Chromium on the agent --
            // avoids fighting Ubuntu's snap-packaged chromium in headless CI.
            // ChromeHeadlessCI (karma.conf.js) adds --no-sandbox, required on
            // Ubuntu 23.10+ where unprivileged user namespaces are locked down.
            steps {
                dir('frontend') {
                    sh 'CHROME_BIN=$(node -e "console.log(require(\'puppeteer\').executablePath())") npx ng test --no-watch --no-progress --browsers=ChromeHeadlessCI'
                }
            }
        }

        stage('Deploy') {
            steps {
                sh loadEnv + 'docker compose down'
                sh loadEnv + 'docker compose up --build -d'
                // Build cache grows with every deploy of every project on this host
                // (it was ~12 GB). Keep the last week's layers so rebuilds stay fast.
                sh 'docker builder prune -f --filter until=168h'
            }
        }

    }
}
