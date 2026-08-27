-- Notificaciones específicas para eventos publicados por Secretaría.
-- ADD VALUE IF NOT EXISTS permite aplicar este cambio más de una vez sin duplicar nada.
ALTER TYPE sagab.tipo_notificacion ADD VALUE IF NOT EXISTS 'CALENDARIO';
