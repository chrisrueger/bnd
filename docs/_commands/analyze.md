---
layout: bnd
title: analyze
summary: |
   Analyze a bnd workspace or its projects for anomalies, bad practices or optimization potential
parent: bnd CLI Commands
note: AUTO-GENERATED FILE - DO NOT EDIT. You can add manual content via same filename in _ext sub-folder. 
---

### Synopsis: 
	   analyze  ...


## Available sub-commands 
-  `bndruns` - List bundles in the repositories of the workspace which are not referenced by any .bndrun file or project of the workspace 

### bndruns 
List bundles in the repositories of the workspace which are not referenced by any .bndrun file (-runfw, -runbundles, -runpath) or project (-buildpath, -testpath, -runpath, ${repo;...}) of the workspace. Without arguments all **/*.bndrun files of the workspace (or project) are analyzed. Files in 'generated' folders are excluded.

#### Synopsis: 
	   bndruns [options]  <[bndrun-glob...]>

##### Options: 
- `[ -e --exclude <string;> ]` Exclude files by pattern
- `[ -f --fail-on <severity> ]` Fail (non-zero exit code) if there is a finding with at least this severity: info, warning or error. Errors while analyzing count as 'error'.
- `[ -F --format <format> ]` Output format: text (default) or json
- `[ -i --ignore <string;> ]` Ignore bundles whose Bundle-SymbolicName matches the glob. Can be repeated.
- `[ -p --project <string> ]` Identify another project
- `[ -v --verbose ]` prints more processing information
- `[ -w --workspace <string> ]` Use the following workspace

<!-- Manual content from: ext/analyze.md --><br /><br />
## Description

`bnd analyze` runs analyses on a bnd workspace or its projects to find anomalies, bad practices or
optimization potential. Each analysis is a sub-command. Running `bnd analyze` without a sub-command lists
the available analyses.

All analyses share these options:

- `--format text|json` selects human readable (default) or machine readable output.
- `--fail-on info|warning|error` makes the command fail (non-zero exit code) if there is at least one
  finding with the given severity or higher. Errors which occurred while analyzing an input
  (e.g. a broken `.bndrun` file) count as `error`. This is useful in CI, e.g. GitHub Actions.
- `--verbose` additionally prints the analyzed and skipped inputs, the message and a hint for each finding.
- `--workspace`, `--project` and `--exclude` select the workspace, project and files, like for `bnd resolve`.

Every finding has the name of the analysis, a rule id, a severity (`info`, `warning`, `error`),
a message, a location (e.g. a file or a repository), the affected element (e.g. a Bundle-SymbolicName)
and an optional hint. A broken input does not abort the analysis; it is reported in the `errors` of the result.

### bndruns

Lists the bundles in the repositories of the workspace which are not referenced anywhere in the workspace.
This helps to clean up repositories and remove bundles which are no longer needed.
It is the same analysis as the experimental _Analyze bndrun..._ action in Bndtools.

A bundle (by its Bundle-SymbolicName) is considered referenced if it occurs in

- `-runfw`, `-runbundles` or `-runpath` of one of the analyzed `.bndrun` files, or
- `-buildpath`, `-testpath`, the classpath or `-runpath` of any project of the workspace, or
- a `${repo;...}` macro of any project or sub-project of the workspace.

Without arguments, all `**/*.bndrun` files of the workspace (or of the project given with `--project`)
are analyzed. Files in `generated` folders are excluded. Standalone `.bndrun` files (with `-standalone`)
are skipped because they do not use the repositories of the workspace.
All repositories of the workspace which implement the OSGi `Repository` interface are analyzed,
except the bnd cache repository.

Each unreferenced bundle is reported as a finding with the rule id `unreferenced-bundle` and severity `info`.
Use `--ignore <bsn-glob>` (repeatable) to ignore bundles.

## Examples

    # list all analyses
    bnd analyze

    # analyze all bndrun files of the workspace
    bnd analyze bndruns

    # only consider the bndrun files of a single project
    bnd analyze bndruns -p com.example.app

    # analyze selected bndrun files, ignore some bundles, fail the CI build if there is any finding
    bnd analyze bndruns --ignore 'org.osgi.*' --fail-on info 'app/*.bndrun'

    # machine readable output
    bnd analyze bndruns --format json

Example text output:

    Local (1):
      INFO     printAndExit                             unreferenced-bundle
    bndruns: 1 finding(s) (0 error, 0 warning, 1 info), 3 input(s) analyzed, 1 skipped, 0 error(s)

Example JSON output:

    {
      "analysis": "bndruns",
      "errors": [],
      "findings": [
        {
          "analysis": "bndruns",
          "element": "printAndExit",
          "hint": "Remove the bundle from the repository if it is no longer needed",
          "location": "Local",
          "message": "Bundle 'printAndExit' in repository 'Local' is not referenced in the workspace",
          "rule": "unreferenced-bundle",
          "severity": "info"
        }
      ],
      "inputs": [
        "p/fw.bndrun",
        "p/bnd.bnd"
      ],
      "skipped": []
    }
