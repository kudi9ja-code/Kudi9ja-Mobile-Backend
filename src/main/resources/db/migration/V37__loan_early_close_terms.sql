-- An admin may close a running loan early on new terms. The loan is repriced,
-- and the terms it was written on are kept here with the reason, so they can
-- go back on it if the closing payment is removed. Null on every other loan.

alter table loan
    add column original_tenure_months      integer,
    add column original_flat_rate          numeric(12, 6),
    add column original_installment_count  integer,
    add column original_repayment_fee_rate numeric(12, 6),
    add column original_repayment_fees     numeric(19, 2),
    add column original_whole_naira        boolean,
    add column original_due_date           timestamp(6) with time zone,
    add column early_close_reason          varchar(500);
