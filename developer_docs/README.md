# Developer Documentation Index

Use this index to jump to the most relevant guidance while working on HMIS. Content is grouped by workflow so duplicated or conflicting instructions are avoided.

## Configuration
- [Application Options](configuration/application-options.md)
- [Bill Number Configuration](configuration/bill-number-config-options.md)
- [Printer Configuration System](configuration/printer-configuration-system.md)

## UI and JSF
- [UI Styling Guidelines](ui/ui-styling-guidelines.md)
- [Comprehensive UI Layout Guide](ui/comprehensive-ui-guidelines.md)
- [UI Best Practices & Troubleshooting](ui/best-practices.md)
- [Icon Management Guidelines](ui/icon-management.md)
- [Page Break Implementation Guide](ui/page-break-implementation-guide.md)
- [JSF AJAX Update Rules](jsf/ajax-update-guidelines.md)
- [Conditional Rendering Guidelines](jsf/conditional-rendering-guidelines.md)

## Security and Persistence
- [Privilege System Reference](security/privilege-system.md)
- [Persistence Workflow](persistence/persistence-workflow.md)

## Deployment and Operations
- [QA Deployment Guide](deployment/qa-deployment-guide.md)
- [QA Troubleshooting](deployment/qa-troubleshooting.md)
- [VM Restart Guide](deployment/vm-restart-guide.md)
- [CI/CD Pipeline Overview](deployment/ci-cd-pipeline-overview.md)

## APIs
- [API Documentation Index](api/README.md) — split into [using-apis/](api/using-apis/) (calling an existing endpoint) and [building-apis/](api/building-apis/) (implementing a new one)

## Development Process
- [Branch Management Workflow](git/branch-management.md)
- [Commit Conventions](git/commit-conventions.md)
- [GitHub Project Board Integration](github/project-board-integration.md)
- [GitHub CLI Usage](github/gh-cli-usage.md)
- [Wiki Publishing Guide](github/wiki-publishing.md)
- [Maven Commands](testing/maven-commands.md)
- [Middleware Simulator](../tools/middleware-simulator/README.md) — run it before you merge a change to the receiving of lab analyzer results
- [DTO Implementation Guidelines](dto/implementation-guidelines.md)
- [Boolean Handling Fix Pattern](dto/boolean-handling-fix.md)
- [Analyzer Simulator](../tools/analyzer-simulator/README.md) — acts as a lab analyzer (ASTM or HL7 on TCP) to test a middleware

## Domain Guides
- [Navigation References](navigation/) *(OPD, Pharmacy, Lab, etc.)*
- [Agent Instructions](agent_instructions/)
- [Pharmacy Fixes](pharmacy/grn-fully-issued-fix.md)
- [Billing Strategy](billing/bill-number-generation-strategy-guide.md)
- [Visit History Business Rule](billing/visit-history-business-rule.md)
- [Client Portal Registration Business Rule](feature/client-portal-registration-business-rule.md)
- [Database Operations](database/)

---
Need a document that is not listed yet? Check the folder directories above or add a short index entry here when introducing new documentation.
