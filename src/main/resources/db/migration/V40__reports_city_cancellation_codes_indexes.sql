-- Reports & Analytics page. All additive.
--  * bookings.city: a normalized city next to the free-text location, so requests can be grouped by city. Backfilled
--    from `location` with the same alias list as service/booking/CityResolver (first match wins); unmatched rows stay
--    NULL and are reported as "Unknown".
--  * bookings.cancellation_reason_code / cancelled_by: structured cancellation data. Old cancelled rows get UNKNOWN,
--    and cancelled_by is read from the timeline ("Cancelled by Velora" = admin, otherwise the customer).
--  * indexes for the date-window scans the reports run.
ALTER TABLE bookings
    ADD COLUMN city                     VARCHAR(80),
    ADD COLUMN cancellation_reason_code VARCHAR(30),
    ADD COLUMN cancelled_by             VARCHAR(20);

UPDATE bookings SET city = CASE
    WHEN lower(location) LIKE '%bengaluru%' OR lower(location) LIKE '%bangalore%' OR lower(location) LIKE '%bengalooru%' THEN 'Bengaluru'
    WHEN lower(location) LIKE '%navi mumbai%' OR lower(location) LIKE '%mumbai%' OR lower(location) LIKE '%bombay%' OR lower(location) LIKE '%thane%' THEN 'Mumbai'
    WHEN lower(location) LIKE '%new delhi%' OR lower(location) LIKE '%delhi%' OR lower(location) LIKE '%noida%' OR lower(location) LIKE '%gurgaon%'
      OR lower(location) LIKE '%gurugram%' OR lower(location) LIKE '%ghaziabad%' OR lower(location) LIKE '%faridabad%' THEN 'Delhi NCR'
    WHEN lower(location) LIKE '%pune%' OR lower(location) LIKE '%pimpri%' OR lower(location) LIKE '%chinchwad%' THEN 'Pune'
    WHEN lower(location) LIKE '%hyderabad%' OR lower(location) LIKE '%secunderabad%' THEN 'Hyderabad'
    WHEN lower(location) LIKE '%chennai%' OR lower(location) LIKE '%madras%' THEN 'Chennai'
    WHEN lower(location) LIKE '%kolkata%' OR lower(location) LIKE '%calcutta%' THEN 'Kolkata'
    WHEN lower(location) LIKE '%ahmedabad%' THEN 'Ahmedabad'
    WHEN lower(location) LIKE '%jaipur%' THEN 'Jaipur'
    WHEN lower(location) LIKE '%lucknow%' THEN 'Lucknow'
    WHEN lower(location) LIKE '%chandigarh%' OR lower(location) LIKE '%mohali%' OR lower(location) LIKE '%panchkula%' THEN 'Chandigarh'
    WHEN lower(location) LIKE '%kochi%' OR lower(location) LIKE '%cochin%' OR lower(location) LIKE '%ernakulam%' THEN 'Kochi'
    WHEN lower(location) LIKE '%indore%' THEN 'Indore'
    ELSE NULL END
WHERE location IS NOT NULL;

UPDATE bookings SET cancellation_reason_code = 'UNKNOWN',
    cancelled_by = CASE WHEN EXISTS (SELECT 1 FROM booking_timeline_events e
                                     WHERE e.booking_id = bookings.id AND e.event_type = 'CANCELLED'
                                       AND e.note = 'Cancelled by Velora')
                        THEN 'ADMIN' ELSE 'CUSTOMER' END
WHERE status = 'CANCELLED';

CREATE INDEX IF NOT EXISTS idx_bookings_created_at ON bookings (created_at);
CREATE INDEX IF NOT EXISTS idx_booking_timeline_events_type_created ON booking_timeline_events (event_type, created_at);
CREATE INDEX IF NOT EXISTS idx_quotations_created_at ON quotations (created_at);
