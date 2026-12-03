"""Datos del taller construidos para las pruebas locales del registro."""
import re
import xml.etree.ElementTree as ET

NS = 'urn:naviwired:cedula'
SOAP_HEADERS = {'Content-Type': 'text/xml; charset=utf-8', 'SOAPAction': '"urn:naviwired:cedula:ValidarCedula"'}


def solicitud_cedula(numero='0100000009'):
    return f'''<s:Envelope xmlns:s="http://schemas.xmlsoap.org/soap/envelope/">
        <s:Body><ValidarCedula xmlns="{NS}"><numero>{numero}</numero></ValidarCedula></s:Body>
    </s:Envelope>'''.encode()


def datos_reto(xml):
    resultado = ET.fromstring(xml).find(f'{{http://schemas.xmlsoap.org/soap/envelope/}}Body/{{{NS}}}ValidarCedulaResponse')
    assert resultado is not None and resultado.findtext(f'{{{NS}}}valida') == 'true'
    pregunta = resultado.findtext(f'{{{NS}}}pregunta')
    a, b = re.fullmatch(r'¿Cuánto es (\d+) \+ (\d+)\?', pregunta).groups()
    return {'retoId': resultado.findtext(f'{{{NS}}}retoId'), 'respuesta': str(int(a) + int(b))}
