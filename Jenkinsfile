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
                sh 'docker compose down'
                sh 'docker compose up --build -d'
                // Build cache grows with every deploy of every project on this host
                // (it was ~12 GB). Keep the last week's layers so rebuilds stay fast.
                sh 'docker builder prune -f --filter until=168h'
            }
        }

    }
}
