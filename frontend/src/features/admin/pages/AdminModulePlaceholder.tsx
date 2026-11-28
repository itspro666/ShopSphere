import { Construction } from 'lucide-react'

interface Props {
  title: string
  description: string
}

function AdminModulePlaceholder({ title, description }: Props) {
  return (
    <section>
      <div className="admin-page-head">
        <div>
          <div className="admin-kicker">SHOPSPHERE OPERATIONS</div>
          <h1 className="admin-page-title">{title}</h1>
          <p className="admin-page-subtitle">{description}</p>
        </div>
      </div>
      <div className="admin-panel">
        <div className="admin-panel-body" style={{ padding: 32 }}>
          <div className="admin-empty">
            <Construction size={28} style={{ margin: '0 auto 12px', color: '#6ee7d2' }} />
            <strong style={{ display: 'block', color: '#eaf1fb', marginBottom: 8 }}>
              This module is not enabled yet
            </strong>
            Its backend workflows and access controls will be implemented before
            this section is made operational.
          </div>
        </div>
      </div>
    </section>
  )
}

export default AdminModulePlaceholder
