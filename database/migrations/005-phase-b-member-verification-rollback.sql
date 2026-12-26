-- Rollback for 005-phase-b-member-verification.sql.
-- MySQL 8 / MariaDB 10.x. Safe to run repeatedly.

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.table_constraints
                WHERE table_schema = DATABASE() AND table_name = 'tempuserdata'
                  AND constraint_name = 'chk_tempuserdata_application_status') > 0,
               'ALTER TABLE tempuserdata DROP CONSTRAINT chk_tempuserdata_application_status',
               'DO 0');
PREPARE phase_b_ddl FROM @ddl;
EXECUTE phase_b_ddl;
DEALLOCATE PREPARE phase_b_ddl;

SET @ddl := IF((SELECT COUNT(*) FROM information_schema.columns
                WHERE table_schema = DATABASE() AND table_name = 'tempuserdata'
                  AND column_name = 'application_status') > 0,
               'ALTER TABLE tempuserdata DROP COLUMN application_status',
               'DO 0');
PREPARE phase_b_ddl FROM @ddl;
EXECUTE phase_b_ddl;
DEALLOCATE PREPARE phase_b_ddl;
