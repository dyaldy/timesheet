import { useCallback, useEffect, useState } from 'react'
import { ApiError } from '../../api/client'
import type { Role, UserResponse } from '../../api/types'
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

  return (
    <section className="users">
      <div className="users-header">
        <h2>Users</h2>
        <button type="button" onClick={() => setShowCreate((open) => !open)}>
          {showCreate ? 'Cancel' : 'New user'}
        </button>
      </div>

      {showCreate && (
        <UserCreateForm
          onCreated={() => {
            setShowCreate(false)
            void reload()
          }}
        />
      )}

      {error !== null && (
        <p className="form-error" role="alert">
          {error}
        </p>
      )}

      {users === null ? (
        <p>Loading…</p>
      ) : (
        <table className="user-table">
          <thead>
            <tr>
              <th>Name</th>
              <th>Email</th>
              <th>Role</th>
              <th>Status</th>
              <th>Actions</th>
            </tr>
          </thead>
          <tbody>
            {users.map((user) => (
              <tr key={user.id}>
                <td>{user.name}</td>
                <td>{user.email}</td>
                <td>
                  <select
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
                <td>{user.status}</td>
                <td>
                  <button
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
      )}
    </section>
  )
}
