#!/usr/bin/env python3
"""Consultar la base local de NAVI sin mostrar su contraseña. Solo lectura."""
import subprocess
from support import ROOT,postgres,database
env=database(postgres(ROOT/'.runtime/postgres'),'navi_wired')
env['PGOPTIONS']='-c default_transaction_read_only=on'
subprocess.run(['psql','-d','navi_wired','-v','ON_ERROR_STOP=1','-P','pager=off','-f',str(ROOT/'docs/consultas-social.sql')],env=env,check=True)
