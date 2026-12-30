-- Run with psql on existing default Smart Logistics databases before rolling out the services.
-- Each database has its own transaction. Existing deliveries and returns are not reclassified.
\set ON_ERROR_STOP on
\set statuses '''CREATED'',''ASSIGNED'',''PICKED_UP'',''IN_TRANSIT'',''AT_HUB'',''OUT_FOR_DELIVERY'',''DELIVERED'',''DELAYED'',''FAILED'',''RETURN_IN_PROGRESS'',''RETURNED'',''CANCELLED'',''LOST'''

\connect shipment_db
BEGIN;
ALTER TABLE shipments ADD COLUMN IF NOT EXISTS recipient_email varchar(255),
    ADD COLUMN IF NOT EXISTS shipping_price numeric(12,2),
    ADD COLUMN IF NOT EXISTS payment_status varchar(20) NOT NULL DEFAULT 'UNPAID',
    ADD COLUMN IF NOT EXISTS shipping_fee_status varchar(20) NOT NULL DEFAULT 'UNPAID',
    ADD COLUMN IF NOT EXISTS cod_status varchar(20) NOT NULL DEFAULT 'NOT_APPLICABLE',
    ADD COLUMN IF NOT EXISTS fee_exempt boolean NOT NULL DEFAULT false,
    ADD COLUMN IF NOT EXISTS delayed boolean NOT NULL DEFAULT false;
ALTER TABLE IF EXISTS outbox_events
    ADD COLUMN IF NOT EXISTS next_attempt_at timestamp,
    ADD COLUMN IF NOT EXISTS last_error varchar(500);
UPDATE shipments
SET shipping_fee_status = COALESCE(NULLIF(payment_status, ''), 'UNPAID'),
    cod_status = 'NOT_APPLICABLE'
WHERE (payment_mode IS NULL OR payment_mode = 'PREPAID')
  AND shipping_fee_status = 'UNPAID'
  AND payment_status IS NOT NULL
  AND payment_status <> 'UNPAID'
  AND payment_status <> 'NOT_APPLICABLE';
UPDATE shipments
SET cod_status = COALESCE(NULLIF(payment_status, ''), 'UNPAID')
WHERE payment_mode = 'COD'
  AND cod_status = 'NOT_APPLICABLE';
UPDATE shipments
SET fee_exempt = true
WHERE fee_exempt = false
  AND (
    id IN (SELECT return_shipment_id FROM return_requests WHERE return_shipment_id IS NOT NULL)
    OR ((payment_mode IS NULL OR payment_mode = 'PREPAID')
        AND shipping_price IS NULL
        AND status NOT IN ('DELIVERED', 'RETURNED', 'CANCELLED'))
  );
ALTER TABLE parcels ADD COLUMN IF NOT EXISTS anomaly varchar(255),
    ADD COLUMN IF NOT EXISTS rescue_scan_driver bigint,
    ADD COLUMN IF NOT EXISTS returned_from_parcel_id bigint;
CREATE UNIQUE INDEX IF NOT EXISTS uq_parcel_return_source ON parcels(returned_from_parcel_id);
ALTER TABLE IF EXISTS return_requests ADD COLUMN IF NOT EXISTS rejection_reason varchar(500);
ALTER TABLE IF EXISTS return_requests DROP CONSTRAINT IF EXISTS return_requests_status_check,
    ADD CONSTRAINT return_requests_status_check CHECK (status IN ('REQUESTED','APPROVED','REJECTED','COMPLETED'));
ALTER TABLE shipments DROP CONSTRAINT IF EXISTS shipments_status_check,
    ADD CONSTRAINT shipments_status_check CHECK (status IN (:statuses));
ALTER TABLE shipment_status_history DROP CONSTRAINT IF EXISTS shipment_status_history_previous_status_check,
    ADD CONSTRAINT shipment_status_history_previous_status_check CHECK (previous_status IN (:statuses)),
    DROP CONSTRAINT IF EXISTS shipment_status_history_new_status_check,
    ADD CONSTRAINT shipment_status_history_new_status_check CHECK (new_status IN (:statuses));
ALTER TABLE notification_logs DROP CONSTRAINT IF EXISTS notification_logs_status_check,
    ADD CONSTRAINT notification_logs_status_check CHECK (status IN (:statuses));
COMMIT;

\connect tracking_db
BEGIN;
ALTER TABLE tracking_events DROP CONSTRAINT IF EXISTS tracking_events_status_check,
    ADD CONSTRAINT tracking_events_status_check CHECK (status IN (:statuses));
ALTER TABLE shipment_tracking_summaries DROP CONSTRAINT IF EXISTS shipment_tracking_summaries_current_status_check,
    ADD CONSTRAINT shipment_tracking_summaries_current_status_check CHECK (current_status IN (:statuses));
ALTER TABLE delay_alerts DROP CONSTRAINT IF EXISTS delay_alerts_status_check,
    ADD CONSTRAINT delay_alerts_status_check CHECK (status IN (:statuses));
COMMIT;

\connect driver_db
BEGIN;
ALTER TABLE route_plans ADD COLUMN IF NOT EXISTS vehicle_awaiting_maintenance bigint,
    ADD COLUMN IF NOT EXISTS manifest_pending boolean,
    ADD COLUMN IF NOT EXISTS rescue_previous_user bigint;
ALTER TABLE route_plans DROP CONSTRAINT IF EXISTS route_plans_status_check,
    ADD CONSTRAINT route_plans_status_check CHECK (status IN ('PENDING','SOLVING','OPTIMIZED','DISPATCHED','COMPLETED'));
COMMIT;

\connect client_db
CREATE UNIQUE INDEX IF NOT EXISTS uq_active_client_user ON clients(user_id) WHERE active AND user_id IS NOT NULL;
