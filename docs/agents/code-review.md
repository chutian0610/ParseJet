# Code review records

Complete a Standards/Spec review before merging. Publish its result as a comment on the pull request
so the review survives session cleanup.

The comment must state:

- Standards findings, separating blocking violations from judgement-call smells.
- Spec findings, separating missing or partial work from out-of-scope behavior.
- Required actions taken before merge and any deferred follow-up issues.

If an axis has no findings, say so explicitly. Do not rely on an agent session log or PR description
alone as the durable review record.
