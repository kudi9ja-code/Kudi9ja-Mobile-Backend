-- Kudi9ja no longer offers savings plans or thrift (ajo) circles. Their tables,
-- their settings, their ledger kinds and their notification kinds go.
--
-- Guarded: if any savings plan, thrift circle or savings ledger line exists,
-- nothing is removed and the deployment stops, because that would be customer
-- money with no record left of it.

do $$
begin
    if exists (select 1 from savings_plan) then
        raise exception 'There are savings plans on record. Nothing removed.';
    end if;
    if exists (select 1 from thrift_circle) or exists (select 1 from thrift_member)
            or exists (select 1 from thrift_contribution) then
        raise exception 'There are thrift circles on record. Nothing removed.';
    end if;
    if exists (select 1 from wallet_transaction
               where kind in ('SAVINGS_LOCK', 'INTEREST_PAYOUT', 'SAVINGS_RELEASE')) then
        raise exception 'There are savings lines in the ledger. Nothing removed.';
    end if;
end $$;

drop table thrift_contribution;
drop table thrift_member;
drop table thrift_circle;
drop table savings_plan;

alter table wallet_transaction drop constraint ck_txn_kind;
alter table wallet_transaction add constraint ck_txn_kind check (kind in (
    'DEPOSIT', 'WITHDRAWAL', 'LOAN_DISBURSEMENT', 'LOAN_REPAYMENT', 'FEE'));

-- Notifications and preferences about the two products: there is nothing left
-- for them to be about.
delete from notification where kind in ('INTEREST', 'MATURITY', 'AUTO_SAVE', 'THRIFT');
delete from notification_preference where kind in ('INTEREST', 'MATURITY', 'AUTO_SAVE', 'THRIFT');

alter table notification drop constraint ck_notification_kind;
alter table notification add constraint ck_notification_kind check (kind in (
    'REPAYMENT_DUE', 'REPAYMENT_PAID', 'SECURITY', 'GENERAL', 'SUPPORT'));

alter table notification_preference drop constraint ck_pref_kind;
alter table notification_preference add constraint ck_pref_kind check (kind in (
    'REPAYMENT_DUE', 'REPAYMENT_PAID', 'SECURITY', 'GENERAL', 'SUPPORT'));

alter table platform_settings drop constraint if exists ck_settings_lock_days;
alter table platform_settings drop constraint if exists ck_settings_savings_rate;
alter table platform_settings drop constraint if exists ck_settings_target_tiers;
alter table platform_settings drop constraint if exists ck_settings_days_per_year;

alter table platform_settings
    drop column savings_annual_rate,
    drop column min_lock_days,
    drop column max_lock_days,
    drop column days_per_year,
    drop column min_savings_amount,
    drop column max_savings_amount,
    drop column target_rate_short,
    drop column target_rate_medium,
    drop column target_rate_long,
    drop column target_tier_medium,
    drop column target_tier_long,
    drop column min_target_months,
    drop column days_per_savings_month,
    drop column min_circle_contribution,
    drop column min_circle_members,
    drop column max_circle_members,
    drop column savings_enabled,
    drop column thrift_enabled;
