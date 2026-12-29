# Security scan around the fix round

## Fix round (step 55)

- before the fix round: Semgrep 5 (ERROR 1, WARNING 4); gitleaks not run; Opengrep not run
- after it: Semgrep 5 (ERROR 1, WARNING 4); gitleaks not run; Opengrep not run
- New findings: 0; findings gone: 0


Semgrep was missing when the fix round started. The scan from before it was made afterwards, on the kept copy of the first version.
