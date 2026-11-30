-- Late charges now start 48 hours after an instalment was due (then every 24
-- hours), instead of the day after. late_charged_through becomes the moment
-- charges were last added up to, and running loans are reset so the next
-- late-charge run works them out again, under the new rule, from the day late
-- charges started.
alter table loan alter column late_charged_through type timestamp(6) with time zone using null;
alter table imported_loan alter column late_charged_through type timestamp(6) with time zone using null;

update loan
   set late_charges = 0
 where status in ('ACTIVE', 'OVERDUE');

update imported_loan
   set late_charges = 0
 where claimed_at is null;
