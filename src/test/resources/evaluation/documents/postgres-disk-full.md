## Symptoms
Writes fail with `ERROR: could not extend file` and SQLSTATE 53100. Reads still work.

## Diagnosis
Run `SELECT slot_name, active FROM pg_replication_slots`. An inactive slot keeps every WAL segment since it was last read, and `pg_wal` grows until the volume is full.

## Mitigation
Drop the inactive slot with `pg_drop_replication_slot`. Never delete files inside `pg_wal` by hand. If the slot is still needed, grow the volume first.

## Prevention
Set `max_slot_wal_keep_size` so that one forgotten replica cannot fill the volume.
