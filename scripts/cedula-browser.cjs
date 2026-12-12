module.exports = async function verificarCedulaDePrueba(page) {
  await page.getByLabel('Cédula ecuatoriana').fill('0100000009');
  await page.getByRole('button', { name: 'Verificar cédula' }).click();
  const respuesta = page.locator('input[name=respuesta]');
  await respuesta.waitFor();
  const pregunta = await respuesta.evaluate(input => input.labels[0].textContent);
  const [, a, b] = pregunta.match(/¿Cuánto es (\d+) \+ (\d+)\?/);
  await respuesta.fill(String(Number(a) + Number(b)));
};
