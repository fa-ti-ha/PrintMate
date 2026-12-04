# PrintMate — CI/CD Laboratory Demonstration Guide

This guide describes a safe, repeatable procedure for demonstrating the automated CI/CD pipeline, status check gates, failure handling, and recovery during a university software engineering laboratory session.

---

## 1. Demonstration Scenario 1: Intentional Commit Message Failure

### Step 1: Create a Demonstration Branch
```bash
git checkout -b demo/invalid-commit-message
```

### Step 2: Make a Trivial Change and Commit with Non-Conventional Message
Edit a line in `README.md` or a comment, then commit:
```bash
git add .
# Commit using an invalid message (violates conventional commits)
git commit -m "Updated readme file." --no-verify
```
*(The `--no-verify` flag bypasses local hooks to test remote CI enforcement).*

### Step 3: Push Branch and Open a Pull Request
```bash
git push -u origin demo/invalid-commit-message
```
Open a Pull Request on GitHub targeting `main`.

### Step 4: Observe CI Failure
1. In the GitHub PR page, the **Checks** section will immediately show:
   - ❌ **`Lint Commit Messages` — Failed**
2. Click **Details** to show the examiner/evaluator the exact error message:
   ```text
   ❌ Invalid commit message: 'Updated readme file.'
      Format must match: <type>(<scope>): <subject>
      Example: feat(order): add cancel endpoint
   ```
3. Show that the **Merge pull request** button is disabled due to the GitHub ruleset.

### Step 5: Fix the Commit and Recover
Amend the commit message to follow conventional standards:
```bash
git commit --amend -m "docs(readme): clarify laboratory demonstration steps"
git push --force-with-lease
```
4. Observe that GitHub Actions automatically triggers a new run, passes the lint check (✅ **Green**), and unlocks the PR.

---

## 2. Demonstration Scenario 2: Intentional Test Failure & Regression Gate

### Step 1: Create a Branch
```bash
git checkout -b demo/intentional-test-failure
```

### Step 2: Break an Assertion in a Unit Test
Open `src/test/java/com/printmate/pricing/PricingStrategyUnitTest.java` and modify an assertion to an impossible value:
```java
// Intentionally broken for lab demonstration:
assertEquals(BigDecimal.valueOf(9999.00), quote.getFinalPrice());
```

### Step 3: Commit and Push
```bash
git add src/test/java/com/printmate/pricing/PricingStrategyUnitTest.java
git commit -m "test(pricing): demonstrate automated regression detection"
git push -u origin demo/intentional-test-failure
```

### Step 4: Observe Test Failure in CI
1. In the GitHub Actions tab, the `build-and-test` job fails.
2. The log will clearly display:
   ```text
   [ERROR] Failures:
   [ERROR]   PricingStrategyUnitTest.testStandardPricing_BlackAndWhite:42
             expected: <9999.00> but was: <20.00>
   ```
3. The PR shows:
   - ❌ **`Build and Test Application` — Failed**
   - Merging is strictly blocked.

### Step 5: Restore the Correct Code
Revert the test file back to its correct state:
```bash
git checkout HEAD~1 -- src/test/java/com/printmate/pricing/PricingStrategyUnitTest.java
git commit -m "fix(pricing): restore accurate pricing assertion"
git push
```
The pipeline runs `clean test verify`, passes with 20/20 green tests, and marks the PR as ready for merge.

---

## 3. Demonstration Scenario 3: Automated Docker Image Publication

When a Pull Request is approved and merged into `main`:
1. The `.github/workflows/publish-image.yml` workflow triggers automatically.
2. It builds the multi-stage Docker image and tags it with both `:latest` and the git SHA.
3. It pushes the container image to GitHub Container Registry (`ghcr.io/<owner>/printmate:latest`).
4. Show the new package listed under your GitHub profile/organization packages page.

