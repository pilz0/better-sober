{
  pkgs,
  androidSdkPkg,
  androidHome,
  treefmtWrapper,
}:
let
  commonEnv = ''
    export JAVA_HOME="${pkgs.jdk17.home}"
    export JDK17_HOME="${pkgs.jdk17.home}"
    export JDK21_HOME="${pkgs.jdk21.home}"
    export ANDROID_HOME="${androidHome}"
    export ANDROID_SDK_ROOT="${androidHome}"
    export TZ="UTC"
    export LANG="en_US.UTF-8"
  '';

  repoRootSnippet = ''
    if ! root="$(git rev-parse --show-toplevel 2>/dev/null)"; then
      echo "Must be run inside a Better Sober git checkout" >&2
      exit 1
    fi
    cd "$root"
  '';

  mkTestRunner =
    {
      name,
      summary,
      extraRuntimeInputs ? [ ],
      body,
    }:
    pkgs.writeShellApplication {
      inherit name;
      runtimeInputs = [
        pkgs.coreutils
        pkgs.git
        pkgs.jdk17
        pkgs.jdk21
        androidSdkPkg
      ]
      ++ extraRuntimeInputs;
      text = ''
        if [ "''${1:-}" = "--help" ] || [ "''${1:-}" = "-h" ]; then
          cat <<'EOF'
        ${name}: ${summary}
        EOF
          exit 0
        fi
        ${commonEnv}
        ${repoRootSnippet}
        ${body}
      '';
    };

  testUnit = mkTestRunner {
    name = "better-sober-test-unit";
    summary = "Run :app debug + release unit tests.";
    body = ''
      ./gradlew \
        :app:testDebugUnitTest \
        :app:testReleaseUnitTest \
        --no-daemon "$@"
    '';
  };

  testProperty = mkTestRunner {
    name = "better-sober-test-property";
    summary = "Run seeded property-based, parser fuzz, and Room export round-trip tests.";
    body = ''
      ./gradlew :app:testDebugUnitTest --no-daemon \
        --tests "*PropertyTest" \
        "$@"
    '';
  };

  testE2e = mkTestRunner {
    name = "better-sober-test-e2e";
    summary = "Run on-device/emulator Compose E2E & instrumented tests (--assemble-only | --class <fqcn>).";
    extraRuntimeInputs = [ pkgs.gnugrep ];
    body = ''
      assemble_only=false
      target_class=""
      gradle_args=()
      while [ "$#" -gt 0 ]; do
        case "$1" in
          --assemble-only)
            assemble_only=true
            shift
            ;;
          --class)
            if [ "$#" -lt 2 ]; then
              echo "--class requires a test class or package argument" >&2
              exit 2
            fi
            target_class="$2"
            shift 2
            ;;
          *)
            gradle_args+=("$1")
            shift
            ;;
        esac
      done

      if [ "$assemble_only" = true ]; then
        exec ./gradlew :app:assembleDebugAndroidTest --no-daemon "''${gradle_args[@]}"
      fi

      online_count="$(adb devices | grep -E -c '[[:space:]]device$' || true)"
      if [ "$online_count" -eq 0 ]; then
        echo "No online Android device or emulator found in 'adb devices'." >&2
        echo "Boot an emulator or pass '--assemble-only' to compile the androidTest APK." >&2
        exit 1
      fi

      if [ -n "$target_class" ]; then
        gradle_args+=("-Pandroid.testInstrumentationRunnerArguments.class=$target_class")
      fi

      ./gradlew :app:connectedDebugAndroidTest --no-daemon "''${gradle_args[@]}"
    '';
  };

  testCompat = mkTestRunner {
    name = "better-sober-test-compat";
    summary = "Run scheduling and backup tests across JDK 17/21 and CI locales.";
    body = ''
      toolchain_paths="-Porg.gradle.java.installations.paths=${pkgs.jdk17.home},${pkgs.jdk21.home}"
      for java_ver in 17 21; do
        for spec in "Europe/Berlin:de:DE" "America/New_York:en:US" "Asia/Tokyo:ja:JP"; do
          tz="''${spec%%:*}"
          rest="''${spec#*:}"
          lang="''${rest%%:*}"
          country="''${rest#*:}"
          echo "=== compat JDK=$java_ver TZ=$tz locale=''${lang}_''${country} ==="
          ./gradlew :app:testDebugUnitTest --no-daemon \
            "$toolchain_paths" \
            "-PtestJavaVersion=$java_ver" \
            "-PtestTimezone=$tz" \
            "-PtestLanguage=$lang" \
            "-PtestCountry=$country" \
            --tests 'foo.pilz.bettersober.scheduled.*' --tests 'foo.pilz.bettersober.data.*' \
            "$@"
        done
      done
    '';
  };

  testStatic = mkTestRunner {
    name = "better-sober-test-static";
    summary = "Run treefmt formatting verification, detektAll, and debug/release Android Lint.";
    extraRuntimeInputs = [ treefmtWrapper ];
    body = ''
      treefmt --ci
      ./gradlew \
        detektAll \
        :app:lintDebug \
        :app:lintRelease \
        --no-daemon "$@"
    '';
  };

  testCoverage = mkTestRunner {
    name = "better-sober-test-coverage";
    summary = "Generate Kover XML/HTML coverage reports and enforce minimum coverage bounds.";
    extraRuntimeInputs = [ pkgs.python3 ];
    body = ''
      ./gradlew \
        :app:koverXmlReportDebug \
        :app:koverHtmlReportDebug \
        :app:koverVerifyDebug \
        --no-daemon "$@"
      python3 - app/build/reports/kover/reportDebug.xml <<'PY'
      import sys, xml.etree.ElementTree as ET
      root = ET.parse(sys.argv[1]).getroot()
      for c in root.findall("counter"):
          t = c.attrib["type"]
          if t in ("INSTRUCTION", "BRANCH", "LINE"):
              cov = int(c.attrib["covered"])
              mis = int(c.attrib["missed"])
              tot = cov + mis
              pct = (100.0 * cov / tot) if tot else 0.0
              print(f"Kover {t}: {cov}/{tot} ({pct:.1f}%)")
      PY
    '';
  };

  testAll = mkTestRunner {
    name = "better-sober-test";
    summary = "Run static analysis, formatting, unit/property/release tests, Kover, and androidTest assembly.";
    extraRuntimeInputs = [
      testStatic
      testUnit
      testCoverage
      testE2e
    ];
    body = ''
      better-sober-test-static "$@"
      better-sober-test-unit "$@"
      better-sober-test-coverage "$@"
      better-sober-test-e2e --assemble-only "$@"
    '';
  };

  verifyAll = mkTestRunner {
    name = "better-sober-verify";
    summary = "Full verification suite: static analysis, unit/property tests, Kover, compat matrix, flake check, and live E2E if a device is online (pass --require-e2e to fail if none).";
    extraRuntimeInputs = [
      pkgs.gnugrep
      testAll
      testCompat
      testE2e
    ];
    body = ''
      require_e2e=false
      gradle_args=()
      while [ "$#" -gt 0 ]; do
        case "$1" in
          --require-e2e)
            require_e2e=true
            shift
            ;;
          *)
            gradle_args+=("$1")
            shift
            ;;
        esac
      done

      better-sober-test "''${gradle_args[@]}"
      better-sober-test-compat "''${gradle_args[@]}"
      nix flake check

      online_count="$(adb devices | grep -E -c '[[:space:]]device$' || true)"
      if [ "$online_count" -gt 0 ]; then
        better-sober-test-e2e "''${gradle_args[@]}"
      elif [ "$require_e2e" = true ]; then
        echo "--require-e2e was passed, but no online device was found in 'adb devices'." >&2
        exit 1
      else
        echo "Skipping live androidTest run (no online device in 'adb devices'; compiled androidTest APK verified)."
      fi
    '';
  };

  allRunners = [
    testUnit
    testProperty
    testE2e
    testCompat
    testStatic
    testCoverage
    testAll
    verifyAll
  ];
in
{
  apps = {
    test = {
      type = "app";
      program = pkgs.lib.getExe testAll;
    };
    test-unit = {
      type = "app";
      program = pkgs.lib.getExe testUnit;
    };
    test-property = {
      type = "app";
      program = pkgs.lib.getExe testProperty;
    };
    test-e2e = {
      type = "app";
      program = pkgs.lib.getExe testE2e;
    };
    test-compat = {
      type = "app";
      program = pkgs.lib.getExe testCompat;
    };
    test-static = {
      type = "app";
      program = pkgs.lib.getExe testStatic;
    };
    test-coverage = {
      type = "app";
      program = pkgs.lib.getExe testCoverage;
    };
    verify = {
      type = "app";
      program = pkgs.lib.getExe verifyAll;
    };
  };

  shellPackages = allRunners;

  checks = src: {
    nix-test-runners =
      pkgs.runCommand "nix-test-runners"
        {
          nativeBuildInputs = allRunners;
        }
        ''
          set -eu
          for bin in better-sober-test better-sober-test-unit better-sober-test-property better-sober-test-e2e better-sober-test-compat better-sober-test-static better-sober-test-coverage better-sober-verify; do
            "$bin" --help >/dev/null
          done
          touch "$out"
        '';

    nix-test-invariants =
      pkgs.runCommand "nix-test-invariants"
        {
          nativeBuildInputs = [ pkgs.python3 ];
        }
        ''
          set -eu
          python3 - ${src} <<'PY'
          import pathlib, re, sys

          root = pathlib.Path(sys.argv[1])

          unit_tests = list((root / "app/src/test").rglob("*Test.kt"))
          prop_tests = list((root / "app/src/test").rglob("*PropertyTest.kt")) + list((root / "app/src/test").rglob("*FuzzTest.kt"))
          e2e_tests = list((root / "app/src/androidTest").rglob("*E2ETest.kt"))
          assert unit_tests and len(prop_tests) >= 3 and e2e_tests
          assert (root / "app/src/androidTest/java/foo/pilz/bettersober/RoomSchemaTest.kt").is_file()

          build_kts = (root / "app/build.gradle.kts").read_text(encoding="utf-8")
          m_bound = re.search(r"minBound\((\d+)\)", build_kts)
          assert m_bound and int(m_bound.group(1)) >= 60, f"Kover minBound must be >= 60, got {m_bound}"

          m_min = re.search(r"minSdk\s*=\s*(\d+)", build_kts)
          m_target = re.search(r"targetSdk\s*=\s*(\d+)", build_kts)
          assert m_min and m_target, "Could not parse minSdk/targetSdk"
          inst_yml = (root / ".github/workflows/instrumented-tests.yml").read_text(encoding="utf-8")
          for api in range(int(m_min.group(1)), int(m_target.group(1)) + 1):
              assert re.search(rf"\b{api}\b", inst_yml), f"API {api} missing from instrumented-tests.yml"

          build_yml = (root / ".github/workflows/build.yml").read_text(encoding="utf-8")
          assert "connected-tests" in build_yml and "quality-gate" in build_yml, "CI aggregator missing gates"

          print(
              f"Test invariants OK: {len(unit_tests)} app tests, {len(prop_tests)} property/fuzz tests, "
              f"{len(e2e_tests)} E2E suites, minBound={m_bound.group(1)}."
          )
          PY
          touch "$out"
        '';
  };
}
