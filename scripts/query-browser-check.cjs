const verificarCedulaDePrueba = require('./cedula-browser.cjs');
const {chromium}=require(process.env.PLAYWRIGHT_MODULE || 'playwright');
const {execFileSync}=require('node:child_process');
const fs=require('node:fs'), path=require('node:path'), assert=require('node:assert/strict');
const base=process.env.NAVI_URL, out=path.resolve(__dirname,'../docs/evidencias');
if(!base || !process.env.DB_URL?.endsWith('/navi_visual')) throw new Error('Ejecuta scripts/visual.py --queries-only con PostgreSQL desechable.');
const checks=[],errors=[],failures=[];
const ok=text=>{checks.push(text);console.log('OK '+text);};
const wait=(page,test)=>page.waitForFunction(test,null,{timeout:15000});
(async()=>{
 const browser=await chromium.launch({headless:true,executablePath:process.env.CHROMIUM_PATH || '/usr/bin/chromium',args:['--no-sandbox']});
 const page=await browser.newPage({viewport:{width:1366,height:768},reducedMotion:'reduce'});
 page.on('pageerror',e=>errors.push(e.message));
 page.on('response',r=>{if(r.status()>=400)failures.push({status:r.status(),url:r.url()});});
 try {
  await page.goto(base); await page.locator('#register-tab').click();
  await page.locator('#auth-alias').fill('paginacion_lain');
  await page.locator('#auth-form [name=correo]').fill('paginacion_lain@prueba.local');
  await page.locator('#auth-password').fill('Clave-paginacion-2026');
  await verificarCedulaDePrueba(page);
  await page.locator('#auth-submit').click(); await page.locator('#window-chats').waitFor();
  const user=await page.evaluate(async()=>(await(await fetch('/api/auth/sesion')).json()).usuario.id);
  assert.ok(Number.isSafeInteger(user));
  // Fixtures explícitos exclusivamente dentro de la base temporal del ejecutor.
  execFileSync('psql',['-d','navi_visual','-v','ON_ERROR_STOP=1','-c',`
   INSERT INTO cliente(nombre,apellido,correo,telefono,origen_id)
   SELECT 'Nombre '||lpad(n::text,2,'0'),'Apellido','cliente'||n||'@test.local','300'||n,(SELECT id FROM origen WHERE codigo='NAVI') FROM generate_series(1,55) n;
   INSERT INTO usuario(alias,correo,password_hash)
   SELECT 'persona'||lpad(n::text,2,'0'),'persona'||n||'@test.local','hash-de-fixture-no-login' FROM generate_series(1,27) n;
   INSERT INTO publicacion(usuario_id,contenido)
   SELECT CASE WHEN n%2=0 THEN ${user} ELSE (SELECT id FROM usuario WHERE alias='persona01') END,
          'Publicación '||lpad(n::text,2,'0') FROM generate_series(1,24) n;
  `],{stdio:'ignore'});

  await page.locator('#nav-contactos').click();
  const contacts=page.getByRole('group',{name:'Paginación de contactos',exact:true});
  await wait(page,()=>document.querySelectorAll('#contact-rows tr').length===20);
  await contacts.getByRole('button',{name:'Siguiente',exact:true}).click();
  await page.locator('#contact-rows tr').first().filter({hasText:'Nombre 21'}).waitFor();
  await contacts.getByRole('button',{name:'Siguiente',exact:true}).click();
  await page.locator('#contact-rows tr').first().filter({hasText:'Nombre 41'}).waitFor();
  await page.locator('#contact-search').fill('Nombre 05');
  await wait(page,()=>document.querySelectorAll('#contact-rows tr').length===1);
  assert.match(await contacts.textContent(),/Página 1 de 1/);
  await page.getByLabel('Campo de búsqueda de contactos').selectOption('nombre');
  await page.locator('#contact-search').fill('Nombre 50');
  await page.locator('#contact-rows tr').first().filter({hasText:'Nombre 50'}).waitFor();
  await page.locator('#contact-search').fill('');
  await page.getByLabel('Orden de contactos').selectOption('nombre:desc');
  await page.locator('#contact-rows tr').first().filter({hasText:'Nombre 55'}).waitFor();
  await page.getByLabel('Resultados por página de contactos').selectOption('50');
  await wait(page,()=>document.querySelectorAll('#contact-rows tr').length===50);
  await contacts.getByRole('button',{name:'Siguiente',exact:true}).click();
  await wait(page,()=>document.querySelectorAll('#contact-rows tr').length===5);
  await page.evaluate(async()=>{
   const session=await(await fetch('/api/auth/sesion')).json();
   const ids=[...document.querySelectorAll('#contact-rows tr td:first-child')].map(n=>Number(n.textContent));
   for(const id of ids){const r=await fetch('/api/clientes/'+id,{method:'DELETE',headers:{'X-CSRF-Token':session.csrf}});if(r.status!==204)throw new Error('Borrado de fixture');}
  });
  await page.locator('#refresh-contacts').click();
  await wait(page,()=>document.querySelectorAll('#contact-rows tr').length===50);
  assert.match(await contacts.textContent(),/Página 1 de 1/);
  await page.screenshot({path:path.join(out,'consultas-contactos-1366.png')});
  ok('Contactos: páginas SQL, búsqueda por campo, orden, tamaño y recuperación al vaciar la última página');

  await page.locator('#nav-amigos').click();
  const people=page.getByRole('group',{name:'Paginación de personas',exact:true});
  await wait(page,()=>document.querySelectorAll('.person-card').length===12);
  await people.getByRole('button',{name:'Siguiente',exact:true}).click();
  await page.locator('.person-card').first().filter({hasText:'@persona13'}).waitFor();
  await people.getByRole('button',{name:'Siguiente',exact:true}).click();
  await wait(page,()=>document.querySelectorAll('.person-card').length===3);
  await page.locator('#people-search').fill('persona0');
  await wait(page,()=>document.querySelectorAll('.person-card').length===9);
  assert.match(await people.textContent(),/Página 1 de 1/);
  ok('Personas: se navega más allá de las primeras 12 cuentas y buscar reinicia la página');

  await page.locator('#nav-muro').click();
  const feed=page.getByRole('group',{name:'Paginación de publicaciones',exact:true});
  await wait(page,()=>document.querySelectorAll('#feed-list .post').length===10);
  await feed.getByRole('button',{name:'Siguiente',exact:true}).click();
  await page.locator('.post > p').first().filter({hasText:'Publicación 14'}).waitFor();
  await feed.getByRole('button',{name:'Siguiente',exact:true}).click();
  await wait(page,()=>document.querySelectorAll('#feed-list .post').length===4);
  await page.getByLabel('Buscar publicaciones').fill('Publicación 03');
  await wait(page,()=>document.querySelectorAll('#feed-list .post').length===1);
  const post=page.locator('#feed-list .post').filter({hasText:'Publicación 03'});
  await post.getByRole('button',{name:'Me gusta: 0',exact:true}).click();
  await post.getByRole('button',{name:'Me gusta: 1',exact:true}).waitFor();
  await page.getByLabel('Filtrar por mi reacción').selectOption('like');
  await post.waitFor();
  await page.getByLabel('Solo mis publicaciones').check();
  await page.getByRole('heading',{name:'No hay publicaciones con estos filtros.'}).waitFor();
  await page.getByLabel('Solo mis publicaciones').uncheck();
  await page.getByLabel('Buscar publicaciones').fill('');
  await page.getByLabel('Filtrar por mi reacción').selectOption('todas');
  await page.getByLabel('Orden del muro').selectOption('likes:desc');
  await page.locator('.post > p').first().filter({hasText:'Publicación 03'}).waitFor();
  await page.screenshot({path:path.join(out,'consultas-muro-1366.png')});
  ok('Muro: páginas, texto, autor propio, reacción del lector y orden por likes ejecutados en SQL');

  for(const width of [390,320]){
   await page.setViewportSize({width,height:844});
   for(const name of ['contactos','muro','amigos']){
    await page.locator('#nav-'+name).click();
    await page.locator('.pagination').waitFor();
    await wait(page,()=>!document.querySelector('.loading-line'));
    assert.equal(await page.evaluate(()=>document.documentElement.scrollWidth),width);
    await page.screenshot({path:path.join(out,`consultas-${name}-${width}.png`)});
   }
  }
  assert.deepEqual(errors,[]); assert.deepEqual(failures,[]);
  fs.writeFileSync(path.join(out,'query-browser-results.json'),JSON.stringify({resultado:'APROBADO',comprobaciones:checks,erroresJavaScript:errors,red:failures,base:'PostgreSQL desechable con fixtures explícitos',movil:'Viewports 390 y 320 px; no es un teléfono físico'},null,2));
 }catch(error){await page.screenshot({path:path.join(out,'fallo-consultas.png')}).catch(()=>{});throw error;}
 finally{await browser.close();}
})().catch(error=>{console.error(error);process.exitCode=1;});
