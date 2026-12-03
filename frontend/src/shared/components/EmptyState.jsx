import Icon from './Icon';
export default function EmptyState({ icon = 'chats', title, children, action }) {
  return (
    <div className="empty-state">
      <span className="empty-symbol">
        <Icon name={icon} size={32} />
      </span>
      <h2>{title}</h2>
      <div className="empty-description">{children}</div>
      {action}
    </div>
  );
}
