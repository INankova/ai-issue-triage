-- A reviewer approves or rejects a reply draft (ROADMAP P7.3). Approving only stores the decision: nothing is posted.
ALTER TABLE reply_draft
    ADD COLUMN decided_at timestamptz,
    -- Set exactly when a reviewer decided, so a decided draft always says when.
    ADD CONSTRAINT reply_draft_decided_at_with_decision
        CHECK ((status IN ('APPROVED', 'REJECTED')) = (decided_at IS NOT NULL));
