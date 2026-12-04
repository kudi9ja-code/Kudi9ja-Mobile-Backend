-- The reviewing admin may also change the amount lent when sending changed
-- terms. Null on offers made before this, which kept the amount applied for.

alter table loan_application
    add column proposed_amount numeric(19, 2);
