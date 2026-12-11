
import { FormEvent, useCallback, useEffect, useRef, useState } from 'react'
import { Routes, Route, Navigate, Link, useNavigate, useParams, useSearchParams } from 'react-router-dom'
import { api, getOnce, setToken, clearToken } from './api'
import './connections.css'
import {
  BookOpen, Users, MessageCircle, CalendarDays, FolderOpen, Bell,
  LogOut, Plus, Search, GraduationCap, LayoutDashboard, Settings,
  UserRound, Copy, Share2, Trash2
} from 'lucide-react'
import { Client } from '@stomp/stompjs'
import SockJS from 'sockjs-client'
import { DemoApp, DEMO_MODE_KEY, isDemoMode } from './demo'

type User = {
  id: number
  name: string
  email: string
  bio?: string
  interests?: string
  course?: string
  branch?: string
  year?: number | string
  profileVisible?: boolean
}

type Group = {
  id: number
  name: string
  subject: string
  description: string
  ownerEmail: string
  isPrivate: boolean
  memberCount: number
  isMember: boolean
  role?: string
  invitationToken?: string
  invitationRevoked?: boolean
}

type ConnectionRequestView = {
  id: number
  senderEmail: string
  receiverEmail: string
  senderName?: string
  receiverName?: string
  senderCourse?: string
  receiverCourse?: string
  senderBranch?: string
  receiverBranch?: string
  senderYear?: number | string
  receiverYear?: number | string
  createdAt?: string
}

type ConnectedStudent = User & {
  connectionRequestId: number
  connectedAt?: string
}

type ConnectionOverview = {
  incoming: ConnectionRequestView[]
  pending: ConnectionRequestView[]
  connected: ConnectedStudent[]
}

type NotificationItem = {
  id: number
  message: string
  type?: string
  link?: string
  read: boolean
  createdAt: string
}

const EMPTY_CONNECTIONS: ConnectionOverview = {
  incoming: [],
  pending: [],
  connected: []
}

const API_URL = import.meta.env.VITE_API_URL || 'http://localhost:8087/api'

function InviteAuth({ onLogin }: { onLogin: (u: User) => void }) {
  const { token } = useParams()
  useEffect(() => {
    if (token) sessionStorage.setItem('pendingInvite', token)
  }, [token])
  return <Auth onLogin={onLogin} />
}

function createSocketClient() {
  const token = localStorage.getItem('sc_token')
  return new Client({
    webSocketFactory: () =>
      new SockJS(API_URL.replace(/\/api\/?$/, '') + '/ws'),
    connectHeaders: token ? { Authorization: 'Bearer ' + token } : {},
    reconnectDelay: 4000
  })
}

function useConnectionUpdates(email: string, onUpdate: () => void) {
  const onUpdateRef = useRef(onUpdate)

  useEffect(() => {
    onUpdateRef.current = onUpdate
  }, [onUpdate])

  useEffect(() => {
    if (!email) return

    const client = createSocketClient()
    let subscription: ReturnType<Client['subscribe']> | undefined
    client.onConnect = () => {
      subscription = client.subscribe(
        '/topic/connections/' + email,
        () => onUpdateRef.current()
      )
    }
    client.activate()

    return () => {
      subscription?.unsubscribe()
      void client.deactivate()
    }
  }, [email])
}

function apiErrorMessage(error: unknown, fallback: string) {
  if (typeof error !== 'object' || error === null || !('response' in error)) {
    return fallback
  }
  const response = error.response
  if (typeof response !== 'object' || response === null || !('data' in response)) {
    return fallback
  }
  const data = response.data
  if (typeof data !== 'object' || data === null || !('error' in data)) {
    return fallback
  }
  return typeof data.error === 'string' ? data.error : fallback
}

function connectionStates(data: ConnectionOverview) {
  const states: Record<string, string> = {}
  const requestIds: Record<string, number> = {}

  data.connected.forEach(student => {
    const email = student.email.toLowerCase()
    states[email] = 'CONNECTED'
    requestIds[email] = student.connectionRequestId
  })
  data.pending.forEach(request => {
    const email = request.receiverEmail.toLowerCase()
    states[email] = 'PENDING'
    requestIds[email] = request.id
  })
  data.incoming.forEach(request => {
    const email = request.senderEmail.toLowerCase()
    states[email] = 'INCOMING'
    requestIds[email] = request.id
  })

  return { states, requestIds }
}

function initials(name?: string) {
  return (name || '?')
    .trim()
    .split(/\s+/)
    .slice(0, 2)
    .map(part => part[0]?.toUpperCase() || '')
    .join('')
}

function formatDate(value?: string) {
  if (!value) return 'Date unavailable'
  const date = new Date(value)
  return Number.isNaN(date.getTime()) ? 'Date unavailable' : date.toLocaleDateString()
}

function Auth({ onLogin }: { onLogin: (u: User) => void }) {
  const [mode, setMode] = useState<'login' | 'register'>('login')
  const [name, setName] = useState('')
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [submitting, setSubmitting] = useState(false)
  const [backendUnavailable, setBackendUnavailable] = useState(false)
  const nav = useNavigate()
  const { token: inviteToken } = useParams()

  const submit = async (e: FormEvent) => {
    e.preventDefault()
    setError('')
    setBackendUnavailable(false)
    setSubmitting(true)

    try {
      const response = await api.post(
        '/auth/' + mode,
        mode === 'login'
          ? { email, password }
          : { name, email, password },
        { timeout: 15000 }
      )

      setToken(response.data.token)

      const currentUser = {
        id: response.data.id,
        name: response.data.name,
        email: response.data.email
      }

      onLogin(currentUser)

      const pendingInvite =
        sessionStorage.getItem('pendingInvite') || inviteToken

      if (pendingInvite) {
        sessionStorage.removeItem('pendingInvite')
        nav('/join-group/' + pendingInvite)
      } else {
        nav('/')
      }
    } catch (error: any) {
      if (!error.response) {
        setError('Backend is waking up. Please retry in a moment.')
        setBackendUnavailable(true)
      } else {
        setError(
          error.response?.data?.error ||
          'Unable to authenticate. Please check your details.'
        )
      }
    } finally {
      setSubmitting(false)
    }
  }

  const enterDemo = () => {
    clearToken()
    localStorage.setItem(DEMO_MODE_KEY, 'true')
    nav('/')
  }

  return (
    <div className="auth">
      <div className="auth-art">
        <div className="brand">
          <img src="/studycircle-logo.png" alt="StudyCircle" className="brand-logo" />
         </div>
        <h1>Better together.<br /><em>Learn together.</em></h1>
        <p>Your campus community for sharing knowledge and making progress together.</p>
      </div>

      <form className="auth-form" onSubmit={submit}>
        <div className="eyebrow">YOUR LEARNING COMMUNITY</div>
        <h2>{mode === 'login' ? 'Welcome back' : 'Create your account'}</h2>
        <p className="muted">
          {mode === 'login'
            ? 'Sign in to continue.'
            : 'Join students learning together.'}
        </p>

        {mode === 'register' && (
          <label>
            Full name
            <input
              required
              value={name}
              onChange={e => setName(e.target.value)}
            />
          </label>
        )}

        <label>
          Email address
          <input
            required
            type="email"
            value={email}
            onChange={e => setEmail(e.target.value)}
          />
        </label>

        <label>
          Password
          <input
            required
            minLength={8}
            type="password"
            value={password}
            onChange={e => setPassword(e.target.value)}
          />
        </label>

        {error && (
          <div className="auth-error">
            <div className="error">{error}</div>
            {mode === 'login' && backendUnavailable && (
              <button
                type="button"
                className="outline-btn retry-btn"
                onClick={() => void submit({ preventDefault: () => undefined } as FormEvent)}
              >
                Retry
              </button>
            )}
          </div>
        )}

        <button className="primary full" disabled={submitting}>
          {submitting
            ? 'Please wait...'
            : mode === 'login'
              ? 'Sign in'
              : 'Create account'}
        </button>

        {mode === 'login' && (
          <>
            <div className="auth-divider"><span>or</span></div>
            <button type="button" className="demo-login-btn" onClick={enterDemo}>
              <span>Explore Demo</span>
              <small>Instant access - no account or backend required</small>
            </button>
          </>
        )}

        <p className="switch">
          {mode === 'login'
            ? 'New to StudyCircle?'
            : 'Already have an account?'}
          {' '}
          <button
            type="button"
            className="link"
            onClick={() => setMode(mode === 'login' ? 'register' : 'login')}
          >
            {mode === 'login' ? 'Create account' : 'Sign in'}
          </button>
        </p>
      </form>
    </div>
  )
}

function App() {
  const [user, setUser] = useState<User | null>(null)
  const [loading, setLoading] = useState(true)
  const [groups, setGroups] = useState<Group[]>([])
  const [pageError, setPageError] = useState('')
  const nav = useNavigate()

  useEffect(() => {
    if (isDemoMode()) {
      setLoading(false)
      return
    }

    if (!localStorage.getItem('sc_token')) {
      setLoading(false)
      return
    }

    getOnce('/auth/me')
      .then(response => setUser(response.data))
      .catch(() => {
        clearToken()
        setUser(null)
      })
      .finally(() => setLoading(false))
  }, [])

  useEffect(() => {
    if (!user) return

    getOnce('/groups')
      .then(response => setGroups(response.data))
      .catch(error => {
        setPageError(
          error.response?.data?.error || 'Could not load groups'
        )
      })
  }, [user])

  if (loading) {
    return <div className="loading">Loading StudyCircle...</div>
  }

  if (isDemoMode()) {
    return (
      <DemoApp onExit={() => {
        localStorage.removeItem(DEMO_MODE_KEY)
        clearToken()
        setUser(null)
        nav('/')
      }} />
    )
  }

  if (!user) {
    return (
      <Routes>
        <Route
          path="/join-group/:token"
          element={<InviteAuth onLogin={setUser} />}
        />
        <Route
          path="*"
          element={<Auth onLogin={setUser} />}
        />
      </Routes>
    )
  }

  const logout = () => {
    clearToken()
    setUser(null)
    setGroups([])
    nav('/')
  }

  const refreshGroups = () =>
    getOnce('/groups').then(response => {
      setGroups(response.data)
      return response.data
    })

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand">
          <span className="brand-icon"><GraduationCap /></span>
          StudyCircle
        </div>

        <div className="workspace">
          <div className="avatar">
            {user.name?.slice(0, 1).toUpperCase()}
          </div>
          <div>
            <b>{user.name}</b>
            <small>Student workspace</small>
          </div>
        </div>

        <div className="nav-label">WORKSPACE</div>

        {[
          [LayoutDashboard, '/', 'Dashboard'],
          [UserRound, '/find-students', 'Find Students'],
          [Users, '/connections', 'My Connections'],
          [MessageCircle, '/messages', 'Messages'],
          [Users, '/groups', 'Study Groups'],
          [FolderOpen, '/resources', 'Resources'],
          [CalendarDays, '/sessions', 'Study Sessions'],
          [Bell, '/notifications', 'Notifications'],
          [Settings, '/profile', 'Profile']
        ].map(([Icon, path, label]: any) => (
          <Link key={label} className="nav-item" to={path}>
            <Icon size={18} />
            {label}
          </Link>
        ))}

        <div className="sidebar-bottom">
          <button className="nav-item" onClick={logout}>
            <LogOut size={18} />
            Sign out
          </button>
        </div>
      </aside>

      <main className="main">
        <header className="topbar">
          <div>
            <div className="eyebrow">STUDENT WORKSPACE</div>
            <h2>StudyCircle</h2>
          </div>
          <div className="top-right">
            <span className="status-dot" />
            Online
            <Link to="/profile" className="avatar">
              {user.name?.slice(0, 1).toUpperCase()}
            </Link>
          </div>
        </header>

        {pageError && (
          <div className="error banner">
            {pageError}
            <button onClick={() => setPageError('')}>Dismiss</button>
          </div>
        )}

        <Routes>
          <Route path="/" element={<Dashboard groups={groups} refresh={refreshGroups} />} />
          <Route path="/groups" element={<Groups groups={groups} refresh={refreshGroups} />} />
          <Route path="/groups/:id" element={<GroupDetails refresh={refreshGroups} />} />
          <Route path="/join-group/:token" element={<JoinGroup />} />
          <Route path="/find-students" element={<FindStudents currentEmail={user.email} />} />
          <Route path="/connections" element={<Connections currentEmail={user.email} />} />
          <Route path="/students/:email" element={<StudentProfile />} />
          <Route path="/messages" element={<PrivateMessages />} />
          <Route path="/resources" element={<Resources />} />
          <Route path="/sessions" element={<Sessions />} />
          <Route path="/notifications" element={<Notifications />} />
          <Route path="/profile" element={<Profile user={user} setUser={setUser} />} />
          <Route path="*" element={<Navigate to="/" replace />} />
        </Routes>
      </main>
    </div>
  )
}

function Dashboard({
  groups,
  refresh
}: {
  groups: Group[]
  refresh: () => Promise<any>
}) {
  const nav = useNavigate()

  return (
    <>
      <section className="welcome">
        <div>
          <div className="eyebrow light">YOUR COMMUNITY, YOUR MOMENTUM</div>
          <h1>Learn together.</h1>
          <p>Find your circle and keep progress moving.</p>
        </div>
        <button className="white-btn" onClick={() => nav('/groups')}>
          <Plus size={17} />
          Explore groups
        </button>
      </section>

      <div className="stat-grid">
        <Stat label="Study groups" value={groups.length} />
        <Stat label="Connections" value="View" />
        <Stat label="Learning mode" value="On" />
      </div>

      <div className="section-head">
        <h3>Your study groups</h3>
        <Link className="text-btn" to="/groups">Explore groups →</Link>
      </div>

      <GroupGrid groups={groups.slice(0, 6)} refresh={refresh} />
    </>
  )
}

function Stat({ label, value }: any) {
  return (
    <div className="stat">
      <div className="stat-icon"><BookOpen /></div>
      <div>
        <small>{label}</small>
        <b>{value}</b>
      </div>
    </div>
  )
}

function Groups({
  groups,
  refresh
}: {
  groups: Group[]
  refresh: () => Promise<any>
}) {
  const [q, setQ] = useState('')
  const [name, setName] = useState('')
  const [subject, setSubject] = useState('')
  const [description, setDescription] = useState('')
  const [isPrivate, setIsPrivate] = useState(false)
  const [error, setError] = useState('')

  const create = async (e: FormEvent) => {
    e.preventDefault()
    setError('')

    try {
      await api.post('/groups', {
        name,
        subject,
        description,
        isPrivate
      })

      setName('')
      setSubject('')
      setDescription('')
      await refresh()
    } catch (error: any) {
      setError(error.response?.data?.error || 'Could not create group')
    }
  }

  return (
    <>
      <div className="section-head">
        <div>
          <h3>Find your study circle</h3>
          <p className="muted">Discover groups or create a space of your own.</p>
        </div>
      </div>

      <div className="two-col">
        <section className="panel">
          <h3>Create a group</h3>
          <form className="stack" onSubmit={create}>
            <label>
              Name
              <input required value={name} onChange={e => setName(e.target.value)} />
            </label>
            <label>
              Subject
              <input required value={subject} onChange={e => setSubject(e.target.value)} />
            </label>
            <label>
              Description
              <textarea value={description} onChange={e => setDescription(e.target.value)} />
            </label>
            <label>
              <input
                type="checkbox"
                checked={isPrivate}
                onChange={e => setIsPrivate(e.target.checked)}
              />
              Invitation-only group
            </label>

            {error && <div className="error">{error}</div>}
            <button className="primary">Create group</button>
          </form>
        </section>

        <section>
          <div className="search">
            <Search />
            <input
              placeholder="Search groups or subjects..."
              value={q}
              onChange={e => setQ(e.target.value)}
            />
          </div>

          <GroupGrid
            groups={groups.filter(g =>
              (g.name + ' ' + g.subject).toLowerCase().includes(q.toLowerCase())
            )}
            refresh={refresh}
          />
        </section>
      </div>
    </>
  )
}

function GroupGrid({
  groups,
  refresh
}: {
  groups: Group[]
  refresh: () => Promise<any>
}) {
  const nav = useNavigate()

  const join = async (group: Group) => {
    try {
      await api.post(`/groups/${group.id}/join`)
      await refresh()
      nav(`/groups/${group.id}`)
    } catch (error: any) {
      alert(error.response?.data?.error || 'Could not join group')
    }
  }

  if (!groups.length) {
    return (
      <div className="empty">
        <Users />
        <h3>No groups found</h3>
      </div>
    )
  }

  return (
    <div className="group-grid">
      {groups.map(group => (
        <article className="group-card" key={group.id}>
          <div className="group-symbol"><BookOpen /></div>
          <div className="tag">
            {group.subject || 'GENERAL'} · {group.memberCount || 0} members
          </div>
          <h3>{group.name}</h3>
          <p>{group.description || 'A place to learn and collaborate.'}</p>

          <div className="card-foot">
            <small>
              {group.isPrivate ? 'Invitation-only' : 'Public'} · {group.ownerEmail}
            </small>
            <button
              className="outline-btn"
              onClick={() =>
                group.isMember
                  ? nav(`/groups/${group.id}`)
                  : join(group)
              }
            >
              {group.isMember ? 'Open' : 'Join group'}
            </button>
          </div>
        </article>
      ))}
    </div>
  )
}

function JoinGroup() {
  const { token } = useParams()
  const nav = useNavigate()
  const [info, setInfo] = useState<any>(null)
  const [error, setError] = useState('')
  const [joining, setJoining] = useState(false)

  useEffect(() => {
    if (!token) return

    getOnce('/groups/invite/' + encodeURIComponent(token))
      .then(response => setInfo(response.data))
      .catch(error => {
        setError(error.response?.data?.error || 'Invalid invitation link')
      })
  }, [token])

  const join = async () => {
    if (!token || joining) return
    setJoining(true)
    setError('')

    try {
      const response = await api.post(
        '/groups/invite/' + encodeURIComponent(token) + '/join'
      )
      nav('/groups/' + response.data.id)
    } catch (error: any) {
      setError(error.response?.data?.error || 'Could not join group')
    } finally {
      setJoining(false)
    }
  }

  if (error) return <div className="panel error">{error}</div>
  if (!info) return <div className="panel">Loading invitation...</div>

  return (
    <section className="panel invite-panel">
      <div className="group-symbol"><Users /></div>
      <div className="tag">{info.subject}</div>
      <h1>{info.name}</h1>
      <p className="muted">{info.description || 'Study circle invitation'}</p>
      <p>
        Created by {info.creatorName || info.ownerEmail} · {info.memberCount} members
      </p>
      <button className="primary" onClick={join} disabled={joining}>
        {joining ? 'Joining...' : 'Join Group'}
      </button>
    </section>
  )
}

function GroupDetails({ refresh }: { refresh: () => Promise<any> }) {
  const { id } = useParams()
  const nav = useNavigate()
  const [group, setGroup] = useState<any>(null)
  const [members, setMembers] = useState<any[]>([])
  const [error, setError] = useState('')
  const [actionError, setActionError] = useState('')

  const load = async () => {
    if (!id) return

    try {
      const response = await getOnce('/groups/' + id)
      setGroup(response.data)
      setError('')
    } catch (error: any) {
      setError(error.response?.data?.error || 'Could not load group')
    }

    try {
      const response = await getOnce('/groups/' + id + '/members')
      setMembers(response.data)
    } catch {
      setMembers([])
    }
  }

  useEffect(() => {
    load()
  }, [id])

  if (error) return <div className="panel error">{error}</div>
  if (!group) return <div className="panel">Loading group...</div>

  const inviteUrl = group.invitationToken
    ? (import.meta.env.VITE_FRONTEND_URL || window.location.origin) +
      '/join-group/' + group.invitationToken
    : ''

  const copy = async () => {
    if (!inviteUrl || group.invitationRevoked) return

    try {
      await navigator.clipboard.writeText(inviteUrl)
      alert('Invitation link copied!')
    } catch {
      setActionError('Could not copy the link. Please copy it manually.')
    }
  }

  const share = async () => {
    if (!inviteUrl || group.invitationRevoked) return

    if (navigator.share) {
      try {
        await navigator.share({
          title: group.name,
          text: 'Join my StudyCircle group',
          url: inviteUrl
        })
      } catch {
        // User cancelled the share dialog.
      }
    } else {
      await copy()
    }
  }

  const runAction = async (action: () => Promise<any>) => {
    setActionError('')
    try {
      await action()
    } catch (error: any) {
      setActionError(error.response?.data?.error || 'Action failed')
    }
  }

  const regenerate = () =>
    runAction(async () => {
      await api.post('/groups/' + id + '/invite/regenerate')
      await load()
      await refresh()
    })

  const revoke = () =>
    runAction(async () => {
      await api.post('/groups/' + id + '/invite/revoke')
      await load()
    })

  const leave = async () => {
    if (!confirm('Leave this group?')) return

    await runAction(async () => {
      await api.post('/groups/' + id + '/leave')
      await refresh()
      nav('/groups')
    })
  }

  const remove = async (email: string) => {
    if (!confirm('Remove this member?')) return

    await runAction(async () => {
      await api.delete(
        '/groups/' + id + '/members/' + encodeURIComponent(email)
      )
      setMembers(current => current.filter(member => member.email !== email))
    })
  }

  const deleteGroup = async () => {
    if (!confirm('Delete this group permanently?')) return

    await runAction(async () => {
      await api.delete('/groups/' + id)
      await refresh()
      nav('/groups')
    })
  }

  return (
    <>
      <section className="panel">
        <div className="section-head">
          <div>
            <div className="tag">{group.subject}</div>
            <h1>{group.name}</h1>
            <p className="muted">{group.description}</p>
          </div>
          <span className="tag">{group.role || 'MEMBER'}</span>
        </div>

        {group.role === 'OWNER' && (
          <div className="invite-box">
            <b>Invitation link</b>
            {inviteUrl ? (
              <>
                <div className="send-row">
                  <input
                    readOnly
                    value={group.invitationRevoked ? 'Revoked' : inviteUrl}
                  />
                  <button
                    className="outline-btn"
                    onClick={copy}
                    disabled={group.invitationRevoked}
                  >
                    <Copy size={14} /> Copy
                  </button>
                  <button
                    className="outline-btn"
                    onClick={share}
                    disabled={group.invitationRevoked}
                  >
                    <Share2 size={14} /> Share
                  </button>
                </div>
              </>
            ) : (
              <p className="muted">No invitation link is currently available.</p>
            )}

            <div className="action-row">
              <button className="text-btn" onClick={regenerate}>Regenerate</button>
              <button className="text-btn danger" onClick={revoke}>Revoke</button>
            </div>
          </div>
        )}

        {actionError && <div className="error">{actionError}</div>}

        <div className="action-row">
          {group.role !== 'OWNER' && (
            <button className="outline-btn" onClick={leave}>Leave group</button>
          )}
          <button className="outline-btn" onClick={load}>Refresh</button>
          {group.role === 'OWNER' && (
            <button className="outline-btn danger" onClick={deleteGroup}>
              <Trash2 size={14} /> Delete group
            </button>
          )}
        </div>
      </section>

      <section className="panel">
        <h3>Members</h3>
        {members.map(member => (
          <div className="resource" key={member.email}>
            <div>
              <b>{member.name || member.email}</b>
              <small>{member.email} · {member.role}</small>
            </div>
            {group.role === 'OWNER' && member.role !== 'OWNER' && (
              <button
                className="outline-btn danger"
                onClick={() => remove(member.email)}
              >
                Remove
              </button>
            )}
          </div>
        ))}
      </section>

      <GroupChat groupId={Number(id)} />
    </>
  )
}

function GroupChat({ groupId }: { groupId: number }) {
  const [messages, setMessages] = useState<any[]>([])
  const [content, setContent] = useState('')
  const [status, setStatus] = useState('Connecting')
  const [error, setError] = useState('')

  useEffect(() => {
    let mounted = true
    const client = createSocketClient()

    getOnce(`/groups/${groupId}/messages`)
      .then(response => {
        if (mounted) setMessages(response.data)
      })
      .catch(error => {
        if (mounted) {
          setError(error.response?.data?.error || 'Could not load messages')
        }
      })

    client.onConnect = () => {
      if (!mounted) return
      setStatus('Connected')

      client.subscribe(`/topic/groups/${groupId}`, frame => {
        try {
          const message = JSON.parse(frame.body)
          setMessages(current =>
            current.some(item => item.id === message.id)
              ? current
              : [...current, message]
          )
        } catch {
          setError('Received an invalid chat message')
        }
      })
    }

    client.onDisconnect = () => {
      if (mounted) setStatus('Reconnecting')
    }

    client.onStompError = () => {
      if (mounted) setStatus('Connection error')
    }

    client.activate()

    return () => {
      mounted = false
      void client.deactivate()
    }
  }, [groupId])

  const send = async (e: FormEvent) => {
    e.preventDefault()
    if (!content.trim()) return

    try {
      const response = await api.post(
        `/groups/${groupId}/messages`,
        { content: content.trim() }
      )

      setMessages(current =>
        current.some(item => item.id === response.data.id)
          ? current
          : [...current, response.data]
      )

      setContent('')
      setError('')
    } catch (error: any) {
      setError(error.response?.data?.error || 'Could not send message')
    }
  }

  return (
    <section className="panel">
      <div className="section-head">
        <h3>Group chat</h3>
        <small className={status === 'Connected' ? 'connected' : 'muted'}>
          {status}
        </small>
      </div>

      {error && <div className="error">{error}</div>}

      <div className="messages">
        {messages.length ? messages.map(message => (
          <div className="message" key={message.id}>
            <b>{message.senderName || message.senderEmail}</b>
            <p>{message.content}</p>
            <small>
              {message.sentAt
                ? new Date(message.sentAt).toLocaleString()
                : ''}
            </small>
          </div>
        )) : <div className="empty">No messages yet</div>}
      </div>

      <form className="send-row" onSubmit={send}>
        <textarea
          rows={1}
          value={content}
          onChange={e => setContent(e.target.value)}
          onKeyDown={e => {
            if (e.key === 'Enter' && !e.shiftKey) {
              e.preventDefault()
              e.currentTarget.form?.requestSubmit()
            }
          }}
          placeholder="Write a message..."
        />
        <button className="primary" disabled={!content.trim()}>Send</button>
      </form>
    </section>
  )
}

function FindStudents({ currentEmail }: { currentEmail: string }) {
  const [q, setQ] = useState('')
  const [students, setStudents] = useState<User[]>([])
  const [states, setStates] = useState<Record<string, string>>({})
  const [requestIds, setRequestIds] = useState<Record<string, number>>({})
  const [connectionsLoading, setConnectionsLoading] = useState(true)
  const [connectionStatusError, setConnectionStatusError] = useState('')
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busyEmail, setBusyEmail] = useState('')

  const refreshConnections = useCallback(async () => {
    const response = await getOnce<ConnectionOverview>('/connections')
    const next = connectionStates(response.data)
    setStates(next.states)
    setRequestIds(next.requestIds)
    setConnectionStatusError('')
  }, [])

  const refreshConnectionsQuietly = useCallback(() => {
    void refreshConnections().catch(error => {
      setConnectionStatusError(apiErrorMessage(error, 'Could not refresh connection status'))
    })
  }, [refreshConnections])

  useEffect(() => {
    let cancelled = false
    setConnectionsLoading(true)
    refreshConnections()
      .catch(error => {
        if (!cancelled) {
          setConnectionStatusError(apiErrorMessage(error, 'Could not load connection status'))
        }
      })
      .finally(() => {
        if (!cancelled) setConnectionsLoading(false)
      })

    return () => {
      cancelled = true
    }
  }, [refreshConnections])

  useConnectionUpdates(currentEmail, refreshConnectionsQuietly)

  useEffect(() => {
    let cancelled = false
    setLoading(true)
    setError('')

    const timer = setTimeout(() => {
      getOnce<User[]>('/students', { params: { q } })
        .then(response => {
          if (!cancelled) setStudents(response.data)
        })
        .catch(error => {
          if (!cancelled) {
            setStudents([])
            setError(apiErrorMessage(error, 'Could not find students'))
          }
        })
        .finally(() => {
          if (!cancelled) setLoading(false)
        })
    }, 250)

    return () => {
      cancelled = true
      clearTimeout(timer)
    }
  }, [q])

  const send = async (email: string) => {
    const key = email.toLowerCase()
    setBusyEmail(key)
    setError('')
    setNotice('')
    try {
      const response = await api.post('/connections/' + encodeURIComponent(email))
      setStates(current => ({ ...current, [key]: 'PENDING' }))
      setRequestIds(current => ({ ...current, [key]: response.data.id }))
      setNotice('Connection request sent.')
      refreshConnectionsQuietly()
    } catch (error) {
      setError(apiErrorMessage(error, 'Could not send request'))
    } finally {
      setBusyEmail('')
    }
  }

  const updateConnection = async (
    email: string,
    endpoint: string,
    method: 'post' | 'delete',
    nextState: string,
    successMessage: string
  ) => {
    const key = email.toLowerCase()
    setBusyEmail(key)
    setError('')
    setNotice('')
    try {
      if (method === 'post') await api.post(endpoint)
      else await api.delete(endpoint)
      setStates(current => ({ ...current, [key]: nextState }))
      if (nextState === 'NONE') {
        setRequestIds(current => {
          const next = { ...current }
          delete next[key]
          return next
        })
      }
      setNotice(successMessage)
      refreshConnectionsQuietly()
    } catch (error) {
      setError(apiErrorMessage(error, 'Could not update connection'))
    } finally {
      setBusyEmail('')
    }
  }

  const retryConnectionStatus = () => {
    setConnectionsLoading(true)
    refreshConnections()
      .catch(error => {
        setConnectionStatusError(apiErrorMessage(error, 'Could not load connection status'))
      })
      .finally(() => setConnectionsLoading(false))
  }

  return (
    <>
      <div className="section-head">
        <div>
          <h3>Find Students</h3>
          <p className="muted">Search by name or college email.</p>
        </div>
      </div>

      <div className="search">
        <Search />
        <input
          value={q}
          onChange={e => setQ(e.target.value)}
          placeholder="Search students..."
          aria-label="Search students by name or email"
        />
      </div>

      {error && <div className="error">{error}</div>}
      {notice && <div className="success-message">{notice}</div>}
      {connectionStatusError && (
        <div className="error">
          {connectionStatusError}
          <button className="text-btn" onClick={retryConnectionStatus}>Retry</button>
        </div>
      )}

      <div className="student-grid">
        {loading ? (
          Array.from({ length: 3 }, (_, index) => (
            <div className="group-card skeleton-card" key={index} aria-hidden="true">
              <span className="skeleton-avatar" />
              <span className="skeleton-line wide" />
              <span className="skeleton-line" />
              <span className="skeleton-line short" />
              <span className="skeleton-button" />
            </div>
          ))
        ) : students.length ? (
          students.map(student => {
            const key = student.email.toLowerCase()
            const status = states[key] || (connectionStatusError ? 'UNKNOWN' : 'NONE')
            const requestId = requestIds[key]
            const busy = busyEmail === key
            const details = [student.course, student.branch, student.year]
              .filter(Boolean).join(' · ')

            return (
              <article className="group-card student-card" key={key}>
                <div className="avatar student-avatar">{initials(student.name)}</div>
                <h3>{student.name}</h3>
                <p className="student-email">{student.email}</p>
                {details && <p className="student-academics">{details}</p>}
                {student.bio && <p className="student-bio">{student.bio}</p>}
                {student.interests && <p className="muted">Interests: {student.interests}</p>}

                <div className="student-actions">
                  {connectionsLoading || busy ? (
                    <button className="outline-btn" disabled>
                      {busy ? 'Updating...' : 'Checking status...'}
                    </button>
                  ) : status === 'UNKNOWN' ? (
                    <button className="outline-btn" disabled>Status unavailable</button>
                  ) : status === 'CONNECTED' ? (
                    <>
                      <StartChatButton email={student.email} onError={setError} />
                      <Link className="outline-btn" to={'/students/' + encodeURIComponent(student.email)}>
                        View Profile
                      </Link>
                      <button
                        className="outline-btn danger"
                        onClick={() => {
                          if (window.confirm(`Remove ${student.name} from your connections?`)) {
                            void updateConnection(
                              student.email,
                              '/connections/' + requestId,
                              'delete',
                              'NONE',
                              'Connection removed.'
                            )
                          }
                        }}
                      >
                        Remove
                      </button>
                    </>
                  ) : status === 'INCOMING' && requestId ? (
                    <>
                      <button
                        className="primary"
                        onClick={() => void updateConnection(
                          student.email, `/connections/${requestId}/accept`, 'post', 'CONNECTED',
                          'Connection accepted.'
                        )}
                      >
                        Accept
                      </button>
                      <button
                        className="outline-btn danger"
                        onClick={() => void updateConnection(
                          student.email, `/connections/${requestId}/reject`, 'post', 'NONE',
                          'Request declined.'
                        )}
                      >
                        Decline
                      </button>
                    </>
                  ) : status === 'PENDING' && requestId ? (
                    <button
                      className="outline-btn"
                      onClick={() => void updateConnection(
                        student.email, `/connections/${requestId}`, 'delete', 'NONE',
                        'Connection request cancelled.'
                      )}
                    >
                      Cancel Request
                    </button>
                  ) : (
                    <button className="primary" onClick={() => void send(student.email)}>
                      Connect
                    </button>
                  )}
                  {status !== 'CONNECTED' && status !== 'NONE' && status !== 'UNKNOWN' && (
                    <span className="status-badge">{status === 'INCOMING' ? 'Request received' : 'Request pending'}</span>
                  )}
                </div>
              </article>
            )
          })
        ) : (
          <div className="empty student-empty">
            <Users />
            <h3>{q.trim() ? 'No matching public profiles' : 'No public student profiles yet'}</h3>
            <p>
              Private profiles stay hidden. Students can enable “Make profile visible to students”
              in Profile to appear in discovery.
            </p>
          </div>
        )}
      </div>
    </>
  )
}

function Connections({ currentEmail }: { currentEmail: string }) {
  const [data, setData] = useState<ConnectionOverview>(EMPTY_CONNECTIONS)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [busyId, setBusyId] = useState<number | null>(null)

  const load = useCallback(async () => {
    const response = await getOnce<ConnectionOverview>('/connections')
    setData({
      incoming: response.data.incoming || [],
      pending: response.data.pending || [],
      connected: response.data.connected || []
    })
  }, [])

  useEffect(() => {
    let cancelled = false
    setLoading(true)
    load()
      .catch(error => {
        if (!cancelled) setError(apiErrorMessage(error, 'Could not load connections'))
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [load])

  const refreshQuietly = useCallback(() => {
    void load().catch(error => setError(apiErrorMessage(error, 'Could not refresh connections')))
  }, [load])

  useConnectionUpdates(currentEmail, refreshQuietly)

  const update = async (
    id: number,
    method: 'post' | 'delete',
    endpoint: string,
    successMessage: string
  ) => {
    setBusyId(id)
    setError('')
    setNotice('')
    try {
      if (method === 'post') await api.post(endpoint)
      else await api.delete(endpoint)
      setNotice(successMessage)
    } catch (error) {
      setError(apiErrorMessage(error, 'Could not update connection'))
      setBusyId(null)
      return
    }
    try {
      await load()
    } catch (error) {
      setError('The action succeeded, but the updated connection list could not be loaded.')
    } finally {
      setBusyId(null)
    }
  }

  const requestCard = (
    request: ConnectionRequestView,
    direction: 'incoming' | 'pending'
  ) => {
    const name = direction === 'incoming'
      ? request.senderName || request.senderEmail
      : request.receiverName || request.receiverEmail
    const email = direction === 'incoming' ? request.senderEmail : request.receiverEmail
    const course = direction === 'incoming' ? request.senderCourse : request.receiverCourse
    const branch = direction === 'incoming' ? request.senderBranch : request.receiverBranch
    const year = direction === 'incoming' ? request.senderYear : request.receiverYear
    const academicInfo = [course, branch, year].filter(Boolean).join(' · ')

    return (
      <article className="connection-card" key={request.id}>
        <div className="avatar">{initials(name)}</div>
        <div className="connection-info">
          <b>{name}</b>
          <small>{email}</small>
          {academicInfo && <small>{academicInfo}</small>}
          <small>{direction === 'incoming' ? 'Received' : 'Sent'} {formatDate(request.createdAt)}</small>
        </div>
        <div className="student-actions">
          {direction === 'incoming' ? (
            <>
              <button
                className="primary"
                disabled={busyId === request.id}
                onClick={() => void update(
                  request.id, 'post', `/connections/${request.id}/accept`, 'Connection accepted.'
                )}
              >
                {busyId === request.id ? 'Updating…' : 'Accept'}
              </button>
              <button
                className="outline-btn danger"
                disabled={busyId === request.id}
                onClick={() => void update(
                  request.id, 'post', `/connections/${request.id}/reject`, 'Request declined.'
                )}
              >
                Decline
              </button>
            </>
          ) : (
            <>
              <span className="status-badge">Pending</span>
              <button
                className="outline-btn"
                disabled={busyId === request.id}
                onClick={() => void update(
                  request.id, 'delete', `/connections/${request.id}`, 'Request cancelled.'
                )}
              >
                Cancel Request
              </button>
            </>
          )}
        </div>
      </article>
    )
  }

  return (
    <>
      <div className="section-head">
        <div>
          <h3>My Connections</h3>
          <p className="muted">Manage requests and stay in touch with your study partners.</p>
        </div>
      </div>
      {error && <div className="error">{error}</div>}
      {notice && <div className="success-message">{notice}</div>}

      <div className="two-col">
        <section className="panel connection-section">
          <div className="connection-section-title">
            <h3>Incoming requests</h3>
            <span className="count-badge">{data.incoming.length}</span>
          </div>
          {loading ? (
            <div className="connection-skeleton" aria-label="Loading incoming requests">
              <span className="skeleton-line wide" /><span className="skeleton-line" />
            </div>
          ) : data.incoming.length ? (
            data.incoming.map(request => requestCard(request, 'incoming'))
          ) : <div className="empty compact-empty">No new connection requests.</div>}
        </section>

        <section className="panel connection-section">
          <div className="connection-section-title">
            <h3>Pending requests</h3>
            <span className="count-badge">{data.pending.length}</span>
          </div>
          {loading ? (
            <div className="connection-skeleton" aria-label="Loading pending requests">
              <span className="skeleton-line wide" /><span className="skeleton-line" />
            </div>
          ) : data.pending.length ? (
            data.pending.map(request => requestCard(request, 'pending'))
          ) : <div className="empty compact-empty">You haven't sent any connection requests.</div>}
        </section>
      </div>

      <section className="panel connection-section connected-section">
        <div className="connection-section-title">
          <h3>Connected students</h3>
          <span className="count-badge">{data.connected.length}</span>
        </div>
        {loading ? (
          <div className="connection-skeleton" aria-label="Loading connected students">
            <span className="skeleton-line wide" /><span className="skeleton-line" />
          </div>
        ) : data.connected.length ? (
          data.connected.map(student => (
            <article className="connection-card" key={student.email}>
              <div className="avatar">{initials(student.name)}</div>
              <div className="connection-info">
                <b>{student.name}</b>
                <small>{student.email}</small>
                <small>{[student.course, student.branch, student.year].filter(Boolean).join(' · ') || 'Academic details not provided'}</small>
                <small>Connected {formatDate(student.connectedAt)}</small>
              </div>
              <div className="student-actions">
                <StartChatButton email={student.email} onError={setError} />
                <Link className="outline-btn" to={'/students/' + encodeURIComponent(student.email)}>
                  View Profile
                </Link>
                <button
                  className="outline-btn danger"
                  disabled={busyId === student.connectionRequestId}
                  onClick={() => {
                    if (window.confirm(`Remove ${student.name} from your connections?`)) {
                      void update(
                        student.connectionRequestId,
                        'delete',
                        `/connections/${student.connectionRequestId}`,
                        'Connection removed.'
                      )
                    }
                  }}
                >
                  {busyId === student.connectionRequestId ? 'Removing…' : 'Remove Connection'}
                </button>
              </div>
            </article>
          ))
        ) : <div className="empty compact-empty">Your connections will appear here.</div>}
      </section>
    </>
  )
}

function StudentProfile() {
  const { email = '' } = useParams()
  const [student, setStudent] = useState<User | null>(null)
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')

  useEffect(() => {
    let cancelled = false
    setLoading(true)
    setError('')
    getOnce<User>('/students/' + encodeURIComponent(email))
      .then(response => {
        if (!cancelled) setStudent(response.data)
      })
      .catch(error => {
        if (!cancelled) setError(apiErrorMessage(error, 'Could not load this profile'))
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [email])

  if (loading) {
    return <div className="panel profile-loading"><span className="skeleton-avatar" /><span className="skeleton-line wide" /><span className="skeleton-line" /></div>
  }
  if (error || !student) {
    return (
      <section className="panel">
        <div className="error">{error || 'Student not found'}</div>
        <Link className="outline-btn" to="/connections">Back to connections</Link>
      </section>
    )
  }

  return (
    <section className="panel student-profile">
      <Link className="text-btn" to="/connections">Back to connections</Link>
      <div className="avatar profile-avatar">{initials(student.name)}</div>
      <h1>{student.name}</h1>
      <p className="student-email">{student.email}</p>
      <p>{[student.course, student.branch, student.year].filter(Boolean).join(' · ') || 'Academic details not provided'}</p>
      {student.bio && <div><h3>About</h3><p>{student.bio}</p></div>}
      {student.interests && <div><h3>Interests</h3><p>{student.interests}</p></div>}
    </section>
  )
}

function StartChatButton({
  email,
  onError
}: {
  email: string
  onError?: (message: string) => void
}) {
  const nav = useNavigate()

  const start = async () => {
    try {
      const response = await api.post(
        '/private/conversations/' + encodeURIComponent(email)
      )
      nav('/messages?conversation=' + response.data.id)
    } catch (error) {
      const message = apiErrorMessage(error, 'Could not start conversation')
      if (onError) onError(message)
      else alert(message)
    }
  }

  return (
    <button className="outline-btn" onClick={start}>
      Message
    </button>
  )
}

function PrivateMessages() {
  const [searchParams] = useSearchParams()
  const requestedConversation = Number(searchParams.get('conversation')) || null

  const [conversations, setConversations] = useState<any[]>([])
  const [active, setActive] = useState<number | null>(requestedConversation)
  const [messages, setMessages] = useState<any[]>([])
  const [content, setContent] = useState('')
  const [status, setStatus] = useState('Connecting')
  const [error, setError] = useState('')

  const load = async () => {
    try {
      const response = await getOnce('/private/conversations')
      setConversations(response.data)

      const requestedExists = requestedConversation &&
        response.data.some((item: any) => item.id === requestedConversation)

      if (requestedExists) {
        setActive(requestedConversation)
      } else if (!active && response.data[0]) {
        setActive(response.data[0].id)
      }
    } catch (error: any) {
      setError(error.response?.data?.error || 'Could not load conversations')
    }
  }

  useEffect(() => {
    load()
  }, [])

  useEffect(() => {
    if (!active) {
      setMessages([])
      return
    }

    let mounted = true
    const client = createSocketClient()

    getOnce('/private/conversations/' + active + '/messages')
      .then(response => {
        if (mounted) setMessages(response.data)
      })
      .catch(error => {
        if (mounted) {
          setError(error.response?.data?.error || 'Could not load conversation')
        }
      })

    client.onConnect = () => {
      if (!mounted) return
      setStatus('Connected')

      client.subscribe('/topic/private/' + active, frame => {
        try {
          const message = JSON.parse(frame.body)
          setMessages(current =>
            current.some(item => item.id === message.id)
              ? current
              : [...current, message]
          )
        } catch {
          setError('Received an invalid chat message')
        }
      })
    }

    client.onDisconnect = () => {
      if (mounted) setStatus('Reconnecting')
    }

    client.onStompError = () => {
      if (mounted) setStatus('Connection error')
    }

    client.activate()

    return () => {
      mounted = false
      void client.deactivate()
    }
  }, [active])

  const send = async (e: FormEvent) => {
    e.preventDefault()
    if (!active || !content.trim()) return

    try {
      const response = await api.post(
        '/private/conversations/' + active + '/messages',
        { content: content.trim() }
      )

      setMessages(current =>
        current.some(item => item.id === response.data.id)
          ? current
          : [...current, response.data]
      )

      setContent('')
      setError('')
      await load()
    } catch (error: any) {
      setError(error.response?.data?.error || 'Could not send message')
    }
  }

  return (
    <div className="two-col">
      <section className="panel">
        <h3>Messages</h3>

        {conversations.length
          ? conversations.map(conversation => (
            <button
              className={'conversation ' + (active === conversation.id ? 'active' : '')}
              key={conversation.id}
              onClick={() => setActive(conversation.id)}
            >
              <b>{conversation.participantName || conversation.participantEmail}</b>
              <small>
                {conversation.unreadCount
                  ? conversation.unreadCount + ' unread'
                  : 'Conversation'}
              </small>
            </button>
          ))
          : <div className="empty">Start a conversation from My Connections</div>}
      </section>

      <section className="panel">
        <div className="section-head">
          <h3>Private chat</h3>
          <small className={status === 'Connected' ? 'connected' : 'muted'}>
            {status}
          </small>
        </div>

        {error && <div className="error">{error}</div>}

        <div className="messages">
          {messages.length
            ? messages.map(message => (
              <div className="message" key={message.id}>
                <b>{message.senderName || message.senderEmail}</b>
                <p>{message.content}</p>
                <small>
                  {message.sentAt
                    ? new Date(message.sentAt).toLocaleString()
                    : ''}
                </small>
              </div>
            ))
            : <div className="empty">No messages yet</div>}
        </div>

        {active && (
          <form className="send-row" onSubmit={send}>
            <textarea
              rows={1}
              value={content}
              onChange={e => setContent(e.target.value)}
              onKeyDown={e => {
                if (e.key === 'Enter' && !e.shiftKey) {
                  e.preventDefault()
                  e.currentTarget.form?.requestSubmit()
                }
              }}
              placeholder="Write a message..."
            />
            <button className="primary" disabled={!content.trim()}>
              Send
            </button>
          </form>
        )}
      </section>
    </div>
  )
}

function Resources() {
  const [items, setItems] = useState<any[]>([])
  const [title, setTitle] = useState('')
  const [subject, setSubject] = useState('')
  const [file, setFile] = useState<File | null>(null)
  const [error, setError] = useState('')
  const [loading, setLoading] = useState(false)

  const load = () =>
    getOnce('/resources')
      .then(response => setItems(response.data))
      .catch(error => {
        setError(error.response?.data?.error || 'Unable to load resources')
      })

  useEffect(() => {
    load()
  }, [])

  const upload = async (e: FormEvent) => {
    e.preventDefault()
    if (!file) {
      setError('Please select a document')
      return
    }

    const data = new FormData()
    data.append('title', title)
    data.append('subject', subject)
    data.append('file', file)

    setLoading(true)
    setError('')

    try {
      await api.post('/resources', data)
      setTitle('')
      setSubject('')
      setFile(null)
      await load()
    } catch (error: any) {
      setError(error.response?.data?.error || 'Upload failed')
    } finally {
      setLoading(false)
    }
  }

  const download = async (item: any) => {
    try {
      const response = await api.get(
        `/resources/${item.id}/download`,
        { responseType: 'blob' }
      )

      const url = URL.createObjectURL(response.data)
      const anchor = document.createElement('a')
      anchor.href = url
      anchor.download = item.fileName || 'resource'
      document.body.appendChild(anchor)
      anchor.click()
      anchor.remove()
      URL.revokeObjectURL(url)
    } catch (error: any) {
      setError(error.response?.data?.error || 'Download failed')
    }
  }

  return (
    <div className="two-col">
      <section className="panel">
        <h3>Share a resource</h3>
        <p className="muted">Upload PDF, text or Word documents up to 10 MB.</p>

        <form className="stack" onSubmit={upload}>
          <label>
            Title
            <input required value={title} onChange={e => setTitle(e.target.value)} />
          </label>
          <label>
            Subject
            <input required value={subject} onChange={e => setSubject(e.target.value)} />
          </label>
          <label>
            Document
            <input
              required
              type="file"
              accept=".pdf,.doc,.docx,.txt"
              onChange={e => setFile(e.target.files?.[0] || null)}
            />
          </label>

          {error && <div className="error">{error}</div>}

          <button className="primary" disabled={loading}>
            {loading ? 'Uploading...' : 'Upload resource'}
          </button>
        </form>
      </section>

      <section className="panel">
        <h3>Resource library</h3>

        {items.length
          ? items.map(item => (
            <div className="resource" key={item.id}>
              <FolderOpen />
              <div>
                <b>{item.title}</b>
                <small>{item.subject} · {item.fileName}</small>
              </div>
              <button className="text-btn" onClick={() => download(item)}>
                Download
              </button>
            </div>
          ))
          : <div className="empty">No resources yet</div>}
      </section>
    </div>
  )
}

function Sessions() {
  const [items, setItems] = useState<any[]>([])
  const [title, setTitle] = useState('')
  const [subject, setSubject] = useState('')
  const [date, setDate] = useState('')
  const [error, setError] = useState('')

  const load = () =>
    getOnce('/sessions')
      .then(response => setItems(response.data))
      .catch(error => {
        setError(error.response?.data?.error || 'Could not load sessions')
      })

  useEffect(() => {
    load()
  }, [])

  const create = async (e: FormEvent) => {
    e.preventDefault()
    setError('')

    if (!date || Number.isNaN(new Date(date).getTime())) {
      setError('Please enter a valid date and time')
      return
    }

    if (new Date(date).getTime() <= Date.now()) {
      setError('Please select a future date and time')
      return
    }

    try {
      await api.post('/sessions', {
        title,
        subject,
        startsAt: new Date(date).toISOString()
      })

      setTitle('')
      setSubject('')
      setDate('')
      await load()
    } catch (error: any) {
      setError(error.response?.data?.error || 'Could not create session')
    }
  }

  return (
    <div className="two-col">
      <section className="panel">
        <h3>Plan a study session</h3>

        <form className="stack" onSubmit={create}>
          <label>
            Session title
            <input required value={title} onChange={e => setTitle(e.target.value)} />
          </label>
          <label>
            Subject
            <input required value={subject} onChange={e => setSubject(e.target.value)} />
          </label>
          <label>
            Date and time
            <input
              required
              type="datetime-local"
              value={date}
              onChange={e => setDate(e.target.value)}
            />
          </label>

          {error && <div className="error">{error}</div>}
          <button className="primary">Create session</button>
        </form>
      </section>

      <section className="panel">
        <h3>Upcoming sessions</h3>

        {items.length
          ? items.map(item => (
            <div className="resource" key={item.id}>
              <CalendarDays />
              <div>
                <b>{item.title}</b>
                <small>
                  {item.subject} · {new Date(item.startsAt).toLocaleString()}
                </small>
              </div>
            </div>
          ))
          : <div className="empty">No upcoming sessions</div>}
      </section>
    </div>
  )
}

function Notifications() {
  const [items, setItems] = useState<NotificationItem[]>([])
  const [loading, setLoading] = useState(true)
  const [error, setError] = useState('')
  const navigate = useNavigate()

  const load = useCallback(async () => {
    const response = await getOnce<NotificationItem[]>('/notifications')
    setItems(response.data)
  }, [])

  useEffect(() => {
    let cancelled = false
    load()
      .catch(error => {
        if (!cancelled) setError(apiErrorMessage(error, 'Could not load notifications'))
      })
      .finally(() => {
        if (!cancelled) setLoading(false)
      })
    return () => {
      cancelled = true
    }
  }, [load])

  const read = async (item: NotificationItem) => {
    setError('')
    try {
      await api.post('/notifications/' + item.id + '/read')
      setItems(current => current.map(notification =>
        notification.id === item.id ? { ...notification, read: true } : notification
      ))
      if (item.link) {
        navigate(item.link)
      }
    } catch (error) {
      setError(apiErrorMessage(error, 'Could not update notification'))
    }
  }

  const readAll = async () => {
    setError('')
    try {
      await api.post('/notifications/read-all')
      setItems(current => current.map(item => ({ ...item, read: true })))
    } catch (error) {
      setError(apiErrorMessage(error, 'Could not mark notifications as read'))
    }
  }

  const unreadCount = items.filter(item => !item.read).length

  return (
    <section className="panel">
      <div className="section-head">
        <h3>Notifications <span className="count-badge">{unreadCount}</span></h3>
        <button className="text-btn" disabled={!unreadCount} onClick={readAll}>
          Mark all as read
        </button>
      </div>

      {error && <div className="error">{error}</div>}

      {loading ? (
        <div className="connection-skeleton" aria-label="Loading notifications">
          <span className="skeleton-line wide" /><span className="skeleton-line" />
        </div>
      ) : items.length
        ? items.map(item => (
          <button
            className={'notification ' + (item.read ? '' : 'unread')}
            key={item.id}
            onClick={() => read(item)}
            aria-label={`Mark notification as read: ${item.message}`}
          >
            <Bell />
            <div>
              <b>{item.message}</b>
              <small>{Number.isNaN(new Date(item.createdAt).getTime())
                ? 'Time unavailable'
                : new Date(item.createdAt).toLocaleString()}</small>
            </div>
          </button>
        ))
        : !error && <div className="empty"><Bell /><h3>You're all caught up</h3></div>}
    </section>
  )
}

function Profile({
  user,
  setUser
}: {
  user: User
  setUser: (u: User) => void
}) {
  const [form, setForm] = useState<User>(user)
  const [message, setMessage] = useState('')

  useEffect(() => {
    getOnce('/auth/me')
      .then(response => {
        setForm(response.data)
        setUser(response.data)
      })
      .catch(() => {
        setMessage('Could not load your profile')
      })
  }, [])

  const save = async (e: FormEvent) => {
    e.preventDefault()
    setMessage('')

    try {
      const response = await api.put('/auth/profile', form)
      setUser(response.data)
      setForm(response.data)
      setMessage('Profile saved successfully')
    } catch (error: any) {
      setMessage(error.response?.data?.error || 'Could not save profile')
    }
  }

  return (
    <section className="panel profile-panel">
      <h3>Profile</h3>

      <form className="stack" onSubmit={save}>
        <label>
          Full name
          <input
            value={form.name || ''}
            onChange={e => setForm({ ...form, name: e.target.value })}
          />
        </label>

        <label>
          College email
          <input value={form.email || ''} readOnly />
        </label>

        <label>
          Bio
          <textarea
            value={form.bio || ''}
            onChange={e => setForm({ ...form, bio: e.target.value })}
          />
        </label>

        <label>
          Interests
          <input
            value={form.interests || ''}
            onChange={e => setForm({ ...form, interests: e.target.value })}
          />
        </label>

        <label>
          Course
          <input
            value={form.course || ''}
            onChange={e => setForm({ ...form, course: e.target.value })}
          />
        </label>

        <label>
          Branch
          <input
            value={form.branch || ''}
            onChange={e => setForm({ ...form, branch: e.target.value })}
          />
        </label>

        <label>
          Year
          <input
            type="number"
            min="1"
            max="8"
            value={form.year || ''}
            onChange={e => setForm({ ...form, year: e.target.value })}
          />
        </label>

        <label>
          <input
            type="checkbox"
            checked={form.profileVisible !== false}
            onChange={e => setForm({
              ...form,
              profileVisible: e.target.checked
            })}
          />
          Make profile visible to students
          <small className="muted">
            When disabled, your profile is excluded from student search. Existing profiles without a saved visibility preference remain private.
          </small>
        </label>

        {message && <div className="muted">{message}</div>}
        <button className="primary">Save profile</button>
      </form>
    </section>
  )
}

export default App
