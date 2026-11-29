-- Late charges are now 0.18% a day of each missed instalment, from the day
-- after it was due, instead of 0.18% of the principal after the final due date.
-- Running loans are reset here so the next late-charge run works them out
-- again, under the new rule, from the day late charges started.
update loan
   set late_charges = 0, late_charged_through = null
 where status in ('ACTIVE', 'OVERDUE');

update imported_loan
   set late_charges = 0, late_charged_through = null
 where claimed_at is null;
