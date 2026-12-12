import { useEffect, useRef, useState } from 'react';
import Icon from '../../shared/components/Icon';
import PageHeader from '../../shared/components/PageHeader';
import EmptyState from '../../shared/components/EmptyState';
import Modal from '../../shared/components/Modal';
import ContactDialog from './ContactDialog';
import Pagination from '../../shared/components/Pagination';
import usePagedCollection from '../../shared/hooks/usePagedCollection';
import useDebouncedValue from '../../shared/hooks/useDebouncedValue';
import * as api from './api';

export default function ContactsPage() {
  const [query, setQuery] = useState(''), [field, setField] = useState('todos'), [sort, setSort] = useState('id:asc');
  const [origin, setOrigin] = useState(''), [origins, setOrigins] = useState([]);
  const settled = useDebouncedValue(query);
  const [order, direction] = sort.split(':');
  const collection = usePagedCollection(api.listContactsPage, { buscar: settled, campo: field, orden: order, direccion: direction, origen: origin });
  const { items: contacts, loading } = collection;
  const [operationError, setError] = useState(''),
    [notice, setNotice] = useState(''),
    [dialog, setDialog] = useState(null),
    [deleting, setDeleting] = useState(null),
    [busy, setBusy] = useState(false);
  const alive = useRef(false);
  const error = operationError || collection.error;
  const load = collection.reload;
  useEffect(() => {
    alive.current = true;
    const controller = new AbortController();
    // Catálogo de la tabla relacionada `origen`: alimenta el filtro y la columna.
    api.listOrigins(controller.signal).then(setOrigins).catch(() => {});
    return () => {
      alive.current = false;
      controller.abort();
    };
  }, []);
  const open = async (id, detail = false) => {
    setError('');
    try {
      const contact = id ? await api.getContact(id) : {};
      if (alive.current) setDialog({ contact, detail });
    } catch (e) {
      if (alive.current) setError(e.message);
    }
  };
  const destroy = async () => {
    setBusy(true);
    setError('');
    try {
      await api.deleteContact(deleting.id);
      setDeleting(null);
      setNotice('Contacto eliminado.');
      await load();
    } catch (e) {
      setError(e.message);
    } finally {
      setBusy(false);
    }
  };
  const filtered = contacts;
  return (
    <section className="page scroll-page" id="window-clientes">
      <PageHeader
        eyebrow="DIRECTORIO / CONTACTOS"
        title="Contactos"
        action={
          <button id="new-contact" className="primary" onClick={() => open()}>
            <Icon name="plus" size={18} />
            Nuevo contacto
          </button>
        }
      >
        Tu directorio de nombres, correos y teléfonos. Para conectar con otras cuentas, usa Amigos.
      </PageHeader>
      <p className="notice" role="status">
        {notice}
      </p>
      <p className="form-error" role="alert">
        {error}
      </p>
      <div className="surface contacts-panel">
        <div className="table-toolbar">
          <label className="search-box">
            <Icon name="search" />
            <input
              id="contact-search"
              maxLength={120}
              aria-describedby="contact-search-limit"
              aria-label="Buscar contactos"
              placeholder="Buscar nombre, correo o teléfono…"
              value={query}
              onChange={(event) => setQuery(event.target.value)}
            />
          </label>
          <button id="refresh-contacts" className="secondary" disabled={collection.refreshing} onClick={load}>
            <Icon name="refresh" size={17} />
            Actualizar
          </button>
        </div>
        <small id="contact-search-limit" className="field-feedback" aria-live="polite">
          {query.length === 120 && 'Has alcanzado el límite de 120 caracteres de búsqueda.'}
        </small>
        <div className="query-controls contacts-query-options">
          <label className="query-filter">Buscar en
            <select aria-label="Campo de búsqueda de contactos" value={field} onChange={(event) => setField(event.target.value)}>
              <option value="todos">Todos los campos</option><option value="nombre">Nombre</option>
              <option value="apellido">Apellido</option><option value="correo">Correo</option><option value="telefono">Teléfono</option>
            </select>
          </label>
          <label className="query-filter">Origen
            <select id="contact-origin" aria-label="Origen de contactos" value={origin} onChange={(event) => setOrigin(event.target.value)}>
              <option value="">Todos los orígenes</option>
              {origins.map((item) => (
                <option key={item.codigo} value={item.codigo}>{item.nombre}</option>
              ))}
            </select>
          </label>
          <label className="query-filter">Ordenar por
            <select aria-label="Orden de contactos" value={sort} onChange={(event) => setSort(event.target.value)}>
              <option value="id:asc">ID ascendente</option><option value="nombre:asc">Nombre A–Z</option>
              <option value="nombre:desc">Nombre Z–A</option><option value="apellido:asc">Apellido A–Z</option><option value="correo:asc">Correo A–Z</option>
            </select>
          </label>
        </div>
        {loading ? (
          <p className="loading-line" role="status">
            Recuperando contactos…
          </p>
        ) : !filtered.length ? (
          <EmptyState
            icon="contacts"
            title={query.trim() || origin ? 'No hay coincidencias.' : 'Tu directorio está vacío.'}
            action={
              !query.trim() && !origin && (
                <button className="primary" onClick={() => open()}>
                  Crear mi primer contacto
                </button>
              )
            }
          >
            {query.trim() || origin
              ? 'Prueba con otro nombre, correo u origen.'
              : 'Guarda un nombre y un correo para empezar.'}
          </EmptyState>
        ) : (
          <div className="table-scroll">
            <table>
              <thead>
                <tr>
                  {['ID', 'Nombre', 'Apellido', 'Correo', 'Teléfono', 'Origen', 'Acciones'].map((label) => (
                    <th key={label}>{label}</th>
                  ))}
                </tr>
              </thead>
              <tbody id="contact-rows">
                {filtered.map((contact) => (
                  <tr key={contact.id}>
                    <td>{String(contact.id).padStart(3, '0')}</td>
                    <td>{contact.nombre}</td>
                    <td>{contact.apellido}</td>
                    <td>{contact.correo}</td>
                    <td>{contact.telefono || '—'}</td>
                    <td className="contact-origin" data-origen={contact.origen}>
                      {contact.origenNombre}
                      {contact.codigoExterno && <small> · {contact.codigoExterno}</small>}
                    </td>
                    <td>
                      <div className="row-actions">
                        <button
                          className="icon-button"
                          aria-label={'Ver ' + contact.nombre}
                          onClick={() => open(contact.id, true)}
                        >
                          <Icon name="contacts" size={18} />
                        </button>
                        <button
                          className="icon-button"
                          aria-label={'Editar ' + contact.nombre}
                          onClick={() => open(contact.id)}
                        >
                          <Icon name="edit" size={18} />
                        </button>
                        <button
                          className="icon-button delete"
                          aria-label={'Eliminar ' + contact.nombre}
                          onClick={() => setDeleting(contact)}
                        >
                          <Icon name="trash" size={18} />
                        </button>
                      </div>
                    </td>
                  </tr>
                ))}
              </tbody>
            </table>
          </div>
        )}
        <Pagination collection={collection} label="contactos" />
      </div>
      {dialog && (
        <ContactDialog
          {...dialog}
          onClose={() => setDialog(null)}
          onSaved={() => {
            setDialog(null);
            setNotice('Contacto guardado.');
            load();
          }}
        />
      )}
      {deleting && (
        <Modal title={'¿Eliminar a ' + deleting.nombre + '?'} onClose={() => setDeleting(null)}>
          <div className="modal-body">
            <p>Se eliminará del directorio. Esta acción no se puede deshacer.</p>
            <p className="form-error" role="alert">
              {error}
            </p>
            <div className="modal-actions">
              <button className="secondary" onClick={() => setDeleting(null)}>
                Conservar
              </button>
              <button className="danger" disabled={busy} onClick={destroy}>
                Eliminar contacto
              </button>
            </div>
          </div>
        </Modal>
      )}
    </section>
  );
}
