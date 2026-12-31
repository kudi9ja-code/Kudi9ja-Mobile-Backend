-- One-off: removes the duplicate 3 months loan of customer K9-8BD80C, at the
-- owner's request on 2026-12-31. The loan was written twice on 30 December
-- 2026: first over 3 months, then again over the right 2 months.
--
-- Goes: the 3 months loan of ₦1,500,000, the application it came from (its
-- photos and guarantors cascade), its three wallet lines (payout, management
-- fee, withdrawal K9-MYAJM1TE0FCN), that withdrawal's record, and the
-- notifications about them. The three lines add up to zero, so the wallet
-- balance and every later line stay right without being touched. The 2 months
-- loan and the repaid one are left alone, and the audit log keeps its history
-- and gains a line saying this was done.
--
-- Refuses, changing nothing, if anything differs from what was reviewed. A
-- database without this customer (a fresh or test one) is left alone.

do $$
declare
    uid        uuid;
    lid        uuid;
    aid        uuid;
    wdr        uuid;
    applied    timestamptz;
    paid_at    timestamptz;
    next_apply timestamptz;
    n          int;
    net        numeric;
begin
    select id into uid from app_user where customer_ref = 'K9-8BD80C';
    if uid is null then
        return;
    end if;

    select count(*) into n from loan
        where user_id = uid and principal = 1500000 and tenure_months = 3;
    if n <> 1 then
        raise exception 'K9-8BD80C has % loans of 1,500,000 over 3 months, not 1. Nothing removed.', n;
    end if;
    select id, disbursed_at into lid, paid_at from loan
        where user_id = uid and principal = 1500000 and tenure_months = 3;

    if not exists (select 1 from loan where id = lid and status = 'ACTIVE'
                     and amount_repaid = 0 and late_charges = 0) then
        raise exception 'The 3 months loan of K9-8BD80C is no longer active and unpaid. Nothing removed.';
    end if;
    select count(*) into n from loan
        where user_id = uid and principal = 1500000 and tenure_months = 2
          and status = 'ACTIVE' and disbursed_at > paid_at;
    if n <> 1 then
        raise exception 'K9-8BD80C does not have the 2 months loan that is to stay. Nothing removed.';
    end if;
    if exists (select 1 from recorded_repayment where loan_id = lid)
            or exists (select 1 from paystack_payment where loan_id = lid)
            or exists (select 1 from pay_in_claim where loan_id = lid)
            or exists (select 1 from loan_document where loan_id = lid)
            or exists (select 1 from imported_loan where loan_id = lid) then
        raise exception 'The 3 months loan of K9-8BD80C has payments or files on it. Nothing removed.';
    end if;

    select count(*) into n from loan_application where loan_id = lid;
    if n <> 1 then
        raise exception 'The 3 months loan of K9-8BD80C has % applications, not 1. Nothing removed.', n;
    end if;
    select id, submitted_at into aid, applied from loan_application where loan_id = lid;
    select min(submitted_at) into next_apply from loan_application
        where user_id = uid and submitted_at > paid_at;
    if next_apply is null then
        raise exception 'K9-8BD80C has no later application for the 2 months loan. Nothing removed.';
    end if;

    select id into wdr from withdrawal_request
        where user_id = uid and reference = 'K9-MYAJM1TE0FCN' and amount = 1480000
          and status = 'APPROVED' and payout_provider = 'MANUAL'
          and requested_at > paid_at and requested_at < next_apply;
    if wdr is null then
        raise exception 'Withdrawal K9-MYAJM1TE0FCN is not as reviewed. Nothing removed.';
    end if;

    -- The payout, the management fee and the withdrawal, and nothing else.
    select count(*),
           coalesce(sum(case when kind = 'LOAN_DISBURSEMENT' then amount else -amount end), 0)
        into n, net
        from wallet_transaction
        where id = wdr or (related_type = 'loan' and related_id = lid);
    if n <> 3 or net <> 0 then
        raise exception 'The 3 months loan of K9-8BD80C has % wallet lines adding up to %, not 3 adding up to 0. Nothing removed.', n, net;
    end if;

    delete from loan_application   where id = aid;
    delete from withdrawal_request where id = wdr;
    delete from wallet_transaction where id = wdr or (related_type = 'loan' and related_id = lid);
    delete from loan               where id = lid;

    delete from notification
        where user_id = uid
          and created_at >= applied - interval '1 minute'
          and created_at < next_apply - interval '1 minute'
          and title in ('Application received', 'New terms for your loan application',
                        'Loan disbursed', 'Withdrawal submitted', 'Withdrawal approved');

    insert into audit_entry (id, actor, category, action, detail, subject_id, subject_label, occurred_at)
    values (gen_random_uuid(), 'System', 'LOAN', 'Duplicate loan removed',
            'At the owner''s request: the ₦1,500,000.00 loan over 3 months, entered by mistake on 30 December 2026, '
                || 'was removed with its application, its payout, its ₦20,000.00 management fee and withdrawal '
                || 'K9-MYAJM1TE0FCN of ₦1,480,000.00. The 2 months loan stays.',
            uid, 'K9-8BD80C', now());
end $$;
