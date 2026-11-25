import { useCallback, useEffect, useState } from 'react'
import { ApiError } from '../../api/client'
import type { Role, UserResponse } from '../../api/types'
import Avatar from '../../components/Avatar'
import UserCreateForm from './UserCreateForm'
import { listUsers, patchUser } from './api'

/**
 * The admin user screen (FR-USER-01/02): list every account, create one, change
 * a role, and activate or deactivate.
 *
 * The route is wrapped in `RequireRole role="ADMIN"`, so a User never reaches
 * this component — but that is only the visible half: `PATCH /api/users/{id}`
 * and the rest of the admin API re-check the role on the server, which is what
 * actually protects the data.
 */
export default function UserListPage() {
  const [users, setUsers] = useState<UserResponse[] | null>(null)
  const [error, setError] = useState<string | null>(null)
  const [showCreate, setShowCreate] = useState(false)
  const [busyId, setBusyId] = useState<number | null>(null)

  const reload = useCallback(async () => {
    try {
      const list = await listUsers()
      setError(null)
      setUsers(list)
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
    }
  }, [])

  useEffect(() => {
    // Initial load. `reload` sets state only after its `await`, so this cannot
    // cascade synchronously; the lint rule cannot see through the await.
    // eslint-disable-next-line react/set-state-in-effect
    void reload()
  }, [reload])

  /**
   * Runs a change and refreshes the list. The server can refuse a change (403
   * for deactivating your own account or the last active admin, 404 for a stale
   * row); its message is what the admin sees.
   */
  async function applyChange(id: number, change: () => Promise<unknown>) {
    setError(null)
    setBusyId(id)
    try {
      await change()
      await reload()
    } catch (caught) {
      setError(caught instanceof ApiError ? caught.message : 'Could not reach the server')
    } finally {
      setBusyId(null)
    }
  }

  // Nothing has loaded and nothing has failed: the list is still on its way.
  const loading = users === null && error === null

  return (
    <section className="page">
      <header className="page__head">
        <div>
          <p className="eyebrow">Administration</p>
          <h2 className="page__title">Users</h2>
          <p className="page__lede">
            Every account in the workspace. Roles and access are changed here; nothing is ever
            deleted, so an account's timesheets stay intact.
          </p>
        </div>
        <div className="page__actions">
          <button
            className={showCreate ? 'btn btn--ghost' : 'btn btn--primary'}
            type="button"
            onClick={() => setShowCreate((open) => !open)}
          >
            {showCreate ? 'Close form' : 'New user'}
          </button>
        </div>
      </header>

      {showCreate && (
        <UserCreateForm
          onCreated={() => {
            setShowCreate(false)
            void reload()
          }}
        />
      )}

      {error !== null && (
        <p className="notice notice--error" role="alert">
          {error}
        </p>
      )}

      {loading && (
        <div className="card" role="status" aria-busy="true">
          <div className="card__body skeleton-stack">
            <span className="skeleton skeleton--line" />
            <span className="skeleton skeleton--line" />
            <span className="skeleton skeleton--line" />
            <span className="visually-hidden">Loading the user list…</span>
          </div>
        </div>
      )}

      {users !== null && (
        <div className="data-table__wrap">
          <table className="data-table">
            <thead>
              <tr>
                <th>Name</th>
                <th>Role</th>
                <th>Status</th>
                <th>Actions</th>
              </tr>
            </thead>
            <tbody>
              {users.map((user) => (
                <tr key={user.id}>
                  <td data-label="Name">
                    <span className="user-cell">
                      <Avatar name={user.name} />
                      <span className="user-cell__meta">
                        <span className="user-cell__name">{user.name}</span>
                        <span className="user-cell__email">{user.email}</span>
                      </span>
                    </span>
                  </td>
                  <td data-label="Role">
                    <select
                      className="select select--compact"
                      aria-label={`Role for ${user.name}`}
                      value={user.role}
                      disabled={busyId === user.id}
                      onChange={(event) =>
                        void applyChange(user.id, () =>
                          patchUser(user.id, { role: event.target.value as Role }),
                        )
                      }
                    >
                      <option value="USER">USER</option>
                      <option value="ADMIN">ADMIN</option>
                    </select>
                  </td>
                  <td data-label="Status">
                    {user.status === 'ACTIVE' ? (
                      <span className="pill pill--sage">
                        <span className="pill__dot" />
                        Active
                      </span>
                    ) : (
                      <span className="pill pill--muted">
                        <span className="pill__dot" />
                        Inactive
                      </span>
                    )}
                  </td>
                  <td data-label="Actions">
                    <button
                      className={
                        user.status === 'ACTIVE' ? 'btn btn--sm btn--danger' : 'btn btn--sm'
                      }
                      type="button"
                      disabled={busyId === user.id}
                      onClick={() =>
                        void applyChange(user.id, () =>
                          patchUser(user.id, {
                            status: user.status === 'ACTIVE' ? 'INACTIVE' : 'ACTIVE',
                          }),
                        )
                      }
                    >
                      {user.status === 'ACTIVE' ? 'Deactivate' : 'Activate'}
                    </button>
                  </td>
                </tr>
              ))}
            </tbody>
          </table>
        </div>
      )}
    </section>
  )
}
