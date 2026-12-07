package com.example.feature.ide.cloud

data class GitHubWorkflowTemplate(
  val id: String,
  val title: String,
  val subtitle: String,
  val filePath: String,
  val yamlContent: String,
)

object GitHubWorkflowTemplates {

  val flutterApkAndAab = GitHubWorkflowTemplate(
    id = "flutter_apk_aab",
    title = "Flutter (Debug APK, Release APK, AAB, Web)",
    subtitle = "Runs flutter pub get, analyze, test, and builds verified Android/Web artifacts",
    filePath = ".github/workflows/devsphere-flutter.yml",
    yamlContent = """name: DevSphere Flutter Build
on:
  workflow_dispatch:
    inputs:
      build_target:
        description: 'Build target (apk-debug | apk-release | appbundle | web)'
        required: false
        default: 'apk-debug'

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'
      - uses: subosito/flutter-action@v2
        with:
          channel: 'stable'
          cache: true
      - name: Install dependencies
        run: flutter pub get
      - name: Analyze & Test
        run: |
          flutter analyze
          flutter test
      - name: Build Debug APK
        if: ${'$'}{{ inputs.build_target == 'apk-debug' || inputs.build_target == '' }}
        run: flutter build apk --debug
      - name: Build Release APK
        if: ${'$'}{{ inputs.build_target == 'apk-release' }}
        run: flutter build apk --release
      - name: Build Release AAB
        if: ${'$'}{{ inputs.build_target == 'appbundle' }}
        run: flutter build appbundle --release
      - name: Build Flutter Web
        if: ${'$'}{{ inputs.build_target == 'web' }}
        run: flutter build web --release
      - name: Upload Build Artifact
        uses: actions/upload-artifact@v4
        with:
          name: flutter-build-output
          path: |
            build/app/outputs/flutter-apk/*.apk
            build/app/outputs/bundle/release/*.aab
            build/web/
          if-no-files-found: error
""",
  )

  val kotlinAndroidApk = GitHubWorkflowTemplate(
    id = "kotlin_compose_apk",
    title = "Kotlin / Jetpack Compose Android CI",
    subtitle = "Runs Gradle unit tests, lint, and builds app-debug.apk / app-release.aab",
    filePath = ".github/workflows/devsphere-android.yml",
    yamlContent = """name: DevSphere Android CI
on:
  workflow_dispatch:

jobs:
  android:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-java@v4
        with:
          distribution: 'temurin'
          java-version: '17'
      - uses: gradle/actions/setup-gradle@v4
      - name: Run unit tests & lint
        run: ./gradlew testDebugUnitTest lintDebug
      - name: Build Debug APK
        run: ./gradlew assembleDebug
      - name: Upload APK Artifact
        uses: actions/upload-artifact@v4
        with:
          name: android-debug-apk
          path: app/build/outputs/apk/debug/*.apk
          if-no-files-found: error
""",
  )

  val nextJs16Ci = GitHubWorkflowTemplate(
    id = "nextjs16_ci",
    title = "Next.js 16 CI & Production Build",
    subtitle = "Uses Node.js 20.9+ to install, lint/test, and verify next build",
    filePath = ".github/workflows/devsphere-nextjs16.yml",
    yamlContent = """name: DevSphere Next.js 16 CI
on:
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: '20.18.0'
      - name: Install dependencies
        run: npm ci || npm install
      - name: Run tests if defined
        run: npm test --if-present
      - name: Next.js Production Build
        run: npm run build
      - name: Upload Production Bundle
        uses: actions/upload-artifact@v4
        with:
          name: nextjs-build
          path: .next/
""",
  )

  val reactViteCi = GitHubWorkflowTemplate(
    id = "react_vite_ci",
    title = "React (Vite) CI & Bundle",
    subtitle = "Installs dependencies, runs tests, and builds production dist/",
    filePath = ".github/workflows/devsphere-react.yml",
    yamlContent = """name: DevSphere React Vite CI
on:
  workflow_dispatch:

jobs:
  build:
    runs-on: ubuntu-latest
    steps:
      - uses: actions/checkout@v4
      - uses: actions/setup-node@v4
        with:
          node-version: '20.18.0'
      - name: Install dependencies
        run: npm ci || npm install
      - name: Run tests
        run: npm test --if-present
      - name: Build production bundle
        run: npm run build
      - name: Upload Vite Dist
        uses: actions/upload-artifact@v4
        with:
          name: react-dist
          path: dist/
""",
  )

  val all: List<GitHubWorkflowTemplate> = listOf(
    flutterApkAndAab,
    kotlinAndroidApk,
    nextJs16Ci,
    reactViteCi,
  )
}
