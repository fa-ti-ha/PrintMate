# PrintMate — GitHub Ruleset & Branch Protection Setup Guide

## 1. Purpose of GitHub Rulesets

GitHub Rulesets allow repository administrators to enforce governance, prevent accidental breakage of the `main` branch, ensure all pull requests are vetted by automated CI pipelines, and maintain high software engineering standards for laboratory demonstrations.

---

## 2. Step-by-Step GitHub Web UI Configuration

To configure the official ruleset on your GitHub repository:

### Step 1: Navigate to Rulesets
1. Open your repository on GitHub (`https://github.com/<owner>/<repo>`).
2. Click the **Settings** tab along the top navigation bar.
3. In the left-hand sidebar, under **Code and automation**, click **Rules** -> **Rulesets**.
4. Click the **New ruleset** green button and select **New branch ruleset**.

---

### Step 2: Configure Ruleset Metadata & Targets
1. **Ruleset Name**: Enter `Protect Main Branch`.
2. **Enforcement status**: Set to **Active** (green dropdown).
3. **Bypass list**: Leave empty (no bypasses, even for administrators, to ensure strict lab verification).
4. **Target branches**:
   - Click **Add target** -> Select **Include default branch** (or specify `main`).

---

### Step 3: Configure Branch Protections
Scroll down to the **Rules** section and configure the following:

#### A. Restrict Deletions & Force Pushes
- [x] **Restrict deletions**: Prevents users from deleting the `main` branch.
- [x] **Block force pushes**: Blocks `git push --force` or `--force-with-lease` on `main`.

#### B. Pull Request Requirements
- [x] **Require a pull request before merging**:
  - **Required approvals**: Set to `1`.
  - [x] **Dismiss stale pull request approvals when new commits are pushed**: Prevents merging unreviewed commits pushed after an initial approval.
  - [x] **Require conversation resolution before merging**: Requires all PR review comments to be explicitly marked resolved.

#### C. Required Status Checks (CI Pipeline)
- [x] **Require status checks to pass before merging**:
  - [x] **Require branches to be up to date before merging**: Ensures PRs are tested against the latest HEAD of `main`.
  - In the **Status checks that are required** search box, add the exact names of the 3 jobs configured in `.github/workflows/ci.yml`:
    1. `Lint Commit Messages` (matches `commit-message-lint`)
    2. `Build and Test Application` (matches `build-and-test`)
    3. `Build and Verify Docker Image` (matches `docker-build`)

#### D. Commit History & Metadata
- [x] **Require linear history**: Enforces squash-merging or rebase-merging to keep git history clean and readable.

---

### Step 4: Save and Verify
1. Click the green **Create** or **Save changes** button at the bottom of the page.
2. The ruleset is now immediately active.
3. To verify: Try running `git push origin main` from a local terminal. Git will reject the push with:
   ```text
   remote: error: GH013: Repository rule violations found for refs/heads/main.
   remote: - Changes must be made through a pull request.
   ```

