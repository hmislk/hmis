## Summary
<!-- What does this PR change, and why? -->

Closes #

## How it was tested
<!-- Menu path used to reach the page, and what you checked. Hide patient details in screenshots. -->

## Production steps
<!-- Each step production needs after this PR deploys: config option (key and value), migration, restart, data step. Give the exact step. Write "none" if there is none. -->

## Checklist
- [ ] Branched from `development` and targets `development`
- [ ] **I did not change the scope of any existing bean** (`@SessionScoped`, `@ViewScoped`, `@RequestScoped`, `@ApplicationScoped`, `@Stateless`, …). If a scope change is unavoidable, I discussed it with the lead developer **before** coding. The `bean-scope-guard` check blocks merge until the lead developer adds `scope-change-approved`. See [Bean Scope Policy](../developer_docs/jsf/bean-scope-policy.md).
- [ ] I did not change the meaning of an existing configuration key
- [ ] No hospital or patient data in this PR, its screenshots or comments
- [ ] The Production steps section names each production step, or says none
