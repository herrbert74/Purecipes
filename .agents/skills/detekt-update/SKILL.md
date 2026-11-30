---
name: detekt-update
description: Update detekt to a new version, three-way merging config/detekt/default-detekt-config.yml with the upstream default config and fixing resulting breakages.
---

# Skill: Detekt update

Use this skill when asked to update detekt (`detekt` in `gradle/libs.versions.toml`) to a new release.

Never commit the merge result or the final fixes unless the user asks. Only the two upstream-default commits in step 2 and 3 are committed by the agent.

## Inputs

- `OLD`: the version currently in `gradle/libs.versions.toml` (key `detekt`).
- `NEW`: the target version (release notes: `https://github.com/detekt/detekt/releases/tag/v<NEW>`).
- Upstream default config for a version `V`:
  `https://raw.githubusercontent.com/detekt/detekt/v<V>/detekt-core/src/main/resources/default-detekt-config.yml`

## Steps

1. **Prepare.** Download both upstream default configs into the scratchpad. Save the project's current `config/detekt/default-detekt-config.yml` from `main` as the "project" version. Create a branch (follow the repo branch naming rule).
2. **Commit the base.** Overwrite `config/detekt/default-detekt-config.yml` with the upstream `OLD` default and commit it.
3. **Commit the target.** Overwrite it with the upstream `NEW` default and commit it. These two commits make the upstream delta reviewable.
4. **Three-way merge** (base = upstream `OLD`, ours = project, theirs = upstream `NEW`), leaving the result uncommitted:
   ```bash
   cp project.yml config/detekt/default-detekt-config.yml
   git merge-file -L project -L old -L new config/detekt/default-detekt-config.yml old.yml new.yml
   ```
   - Resolve conflicts by hand. Typical causes: rules moved between rule sets (for example the `standard-library` section in 2.0.0-alpha.7), removed properties the project had already deleted (keep them deleted if still valid upstream only when the project removed them on purpose), and removed rules or sections.
   - Keep the project's formatting (indentation, list style) and its custom `purecipes:` rule set.
   - Check the project's own customisations in moved rules survived (diff the result against upstream `NEW`; only intentional project overrides should remain).
5. **Classify upstream changes** by comparing `OLD` and `NEW` (parse both YAMLs, e.g. with `ruby -ryaml`; plain `python3` has no yaml module here):
   - **New rules**: decide enable or disable using the project's existing config as the guide, and give the user a recommendation per rule. Do not silently enable new rules.
   - **Default flips** (`active` changed): they flow through the merge when the project did not override the rule. Report them, as they can introduce violations.
   - **Changed property defaults** and removed rules.
6. **Bump versions.** Set `detekt` in `gradle/libs.versions.toml`. Also check third-party plugins built against detekt-api, which can crash with `NoSuchMethodError` on `dev.detekt.api.*` when binary-incompatible: `detekt-compose` (`io.nlopez.compose.rules:detekt`; check Maven Central for a newer version) and the project's own `rules` module.
7. **Run `./gradlew detektAll`.** Fix the breakages in a separate step (separate commit if the user requests one):
   - Prefer fixing the code.
   - Do not use `@Suppress`. If a newly active rule is a poor fit (for example `StringShouldBeRawString` flags TSV strings with `\t`), recommend disabling it in the config and ask the user.
8. **Report** to the user: conflicts and how they were resolved, new rules with recommendation, default flips, plugin bumps, remaining detekt findings.

## Version history

- 2.0.0-alpha.6 -> 2.0.0-alpha.7: new `standard-library` rule set (many rules moved into it), `processors` section and two console reports removed, `detekt-compose` needed 0.6.8 -> 0.6.10, `StringShouldBeRawString` default flipped to active (kept disabled here).
