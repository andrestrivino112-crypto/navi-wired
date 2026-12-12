#!/usr/bin/env python3
"""Genera docs/bd.sql (lo que se presenta) a partir de schema.sql + data.sql (lo que Spring Boot ejecuta)."""
import sys
from pathlib import Path

RAIZ = Path(__file__).resolve().parents[1]
RECURSOS = RAIZ / 'backend/src/main/resources'
CABECERA = """-- bd.sql · NAVI WIRED · PostgreSQL 14 o superior
-- Corre desde cero y sin errores:   createdb navi_wired && psql -d navi_wired -v ON_ERROR_STOP=1 -f docs/bd.sql
-- Es idempotente. No lo edites a mano: es schema.sql + data.sql (python3 scripts/generar-bd-sql.py lo regenera
-- y BdSqlTest falla si está desactualizado).
--
"""


def main():
    esquema = (RECURSOS / 'schema.sql').read_text(encoding='utf-8')
    semilla = (RECURSOS / 'data.sql').read_text(encoding='utf-8')
    (RAIZ / 'docs/bd.sql').write_text(CABECERA + esquema + '\n' + semilla, encoding='utf-8')
    print('docs/bd.sql actualizado')


if __name__ == '__main__':
    sys.exit(main())
