-- Backfill VIEW_OWN_COMPANY_DATA permission for existing SUPER_ADMIN and ADMIN accounts
INSERT INTO user_permissions (user_id, permission)
SELECT u.id, 'VIEW_OWN_COMPANY_DATA'
FROM users u
WHERE u.role IN ('SUPER_ADMIN', 'ADMIN')
  AND NOT EXISTS (
      SELECT 1
      FROM user_permissions up
      WHERE up.user_id = u.id
        AND up.permission = 'VIEW_OWN_COMPANY_DATA'
  );
