-- One-off: removes the test loan of customer K9-227905 (Ayinde Abiodun) and
-- everything it left behind, at the owner's request on 2026-12-31. No real
-- money moved: both withdrawals were declined and nothing came through
-- Paystack.
--
-- Goes: the ₦545,000 loan of 16 November 2026, its application (photos and
-- guarantors cascade), the ₦605,495 cash repayment recorded on it, the 6
-- wallet lines, the 2 declined withdrawals, and the notifications about them.
-- The wallet is left at zero. The account, its admin access and its loan
-- officer are not touched; the audit log keeps its history and gains a line
-- saying this was done.
--
-- Refuses, changing nothing, if the account holds anything other than what
-- was reviewed. A database without this customer (a fresh or test one) is
-- left alone.

do $$
declare
    uid     uuid;
    lid     uuid;
    applied timestamptz;
    n       int;
    n_other int;
    net     numeric;
begin
    select id into uid from app_user where customer_ref = 'K9-227905';
    if uid is null then
        return;
    end if;

    select count(*), count(*) filter (where not (principal = 545000 and tenure_months = 1
                                                 and status = 'REPAID' and amount_repaid = 605495))
        into n, n_other from loan where user_id = uid;
    if n <> 1 or n_other <> 0 then
        raise exception 'K9-227905 has % loans (% not as reviewed), not the 1 reviewed. Nothing removed.', n, n_other;
    end if;
    select id into lid from loan where user_id = uid;

    select count(*), count(*) filter (where loan_id is distinct from lid), min(submitted_at)
        into n, n_other, applied from loan_application where user_id = uid;
    if n <> 1 or n_other <> 0 then
        raise exception 'K9-227905 has % loan applications, not the 1 reviewed. Nothing removed.', n;
    end if;

    select count(*), count(*) filter (where amount <> 605495)
        into n, n_other from recorded_repayment where loan_id = lid;
    if n <> 1 or n_other <> 0 then
        raise exception 'The loan of K9-227905 has % recorded repayments, not the 1 reviewed. Nothing removed.', n;
    end if;

    if exists (select 1 from paystack_payment where user_id = uid or loan_id = lid)
            or exists (select 1 from pay_in_claim where user_id = uid or loan_id = lid)
            or exists (select 1 from imported_loan where user_id = uid or loan_id = lid)
            or exists (select 1 from loan_document where loan_id = lid) then
        raise exception 'K9-227905 has payments, entered loans or files that were not reviewed. Nothing removed.';
    end if;

    select count(*), count(*) filter (where status <> 'DECLINED' or amount <> 534100
                                         or reference not in ('K9-MWJEJ82G18NU', 'K9-MYAJN7N91DN6'))
        into n, n_other from withdrawal_request where user_id = uid;
    if n <> 2 or n_other <> 0 then
        raise exception 'K9-227905 has % withdrawals (% not as reviewed), not the 2 declined ones. Nothing removed.', n, n_other;
    end if;

    select count(*),
           coalesce(sum(case when kind in ('DEPOSIT', 'LOAN_DISBURSEMENT') then amount else -amount end), 0)
        into n, net from wallet_transaction where user_id = uid;
    if n <> 6 or net <> 534100
            or not exists (select 1 from wallet where user_id = uid and balance = 534100) then
        raise exception 'K9-227905 has % wallet lines adding up to %, not the 6 adding up to 534100. Nothing removed.', n, net;
    end if;

    delete from loan_application   where user_id = uid;
    delete from recorded_repayment where loan_id = lid;
    delete from withdrawal_request where user_id = uid;
    delete from wallet_transaction where user_id = uid;
    delete from loan               where id = lid;

    update wallet set balance = 0, updated_at = now() where user_id = uid;

    delete from notification
        where user_id = uid
          and created_at >= applied - interval '1 minute'
          and title in ('Application received', 'New terms for your loan application', 'Loan disbursed',
                        'Withdrawal submitted', 'Withdrawal declined', 'Repayment received', 'Loan cleared',
                        'Loan paid off', 'A repayment is due soon', 'A repayment is due today');

    insert into audit_entry (id, actor, category, action, detail, subject_id, subject_label, occurred_at)
    values (gen_random_uuid(), 'System', 'LOAN', 'Test loan removed',
            'At the owner''s request: the ₦545,000.00 test loan of 16 November 2026 was removed with its application, '
                || 'the ₦605,495.00 cash repayment recorded on it, the 6 wallet lines and the 2 declined withdrawals '
                || 'of ₦534,100.00. Wallet set from ₦534,100.00 to ₦0.00.',
            uid, 'K9-227905', now());
end $$;
