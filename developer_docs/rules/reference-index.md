# Reference index

Moved from the root CLAUDE.md; each rule there links here. The rules are unchanged.

- Persistence/deployment: [JNDI dev vs prod](../deployment/persistence-verification.md) · [Windows remote access](../deployment/windows-remote-access-tips.md) · [Migrating a stale hospital DB](../deployment/migrating-a-stale-hospital-to-development.md) (always E2E-test a real OPD bill settle)
- Migrations must detect table-name case: [Migration Guide § case sensitivity](../database/migration-development-guide.md#cross-deployment-case-sensitivity-must) · Excel export of HTML tables: [guide](../feature/excel-export-html-table.md)
- Database access (production reads, QA and local writes): [rules](database-access.md)
- Lab analyzer results (`ws/lims`, `mwapi.xhtml`): [middleware simulator](../../tools/middleware-simulator/README.md), run before a merge
- Inward: [navigation](../navigation/inward_navigation.md) · [CC settlement](../billing/inward-cc-settlement-tracking.md)
- Lab middleware tests with no analyzer: [analyzer simulator](../../tools/analyzer-simulator/README.md)
- Subagents (`.claude/agents/`): [Agent authoring](../process/agent-authoring.md); CI `agent-lint` checks frontmatter.
