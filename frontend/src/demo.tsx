import { FormEvent, useState } from 'react'
import { Link, Route, Routes, useNavigate, useParams } from 'react-router-dom'
import {
  Bell, BookOpen, CalendarDays, FolderOpen, GraduationCap, LayoutDashboard,
  LogOut, MessageCircle, Plus, Search, Settings, Trash2, UserRound, Users
} from 'lucide-react'

export const DEMO_MODE_KEY = 'sc_demo_mode'
export const isDemoMode = () => localStorage.getItem(DEMO_MODE_KEY) === 'true'

type DemoProfile = {
  name: string
  email: string
  bio: string
  interests: string
  course: string
  branch: string
  year: string
}

type DemoGroup = {
  id: number
  name: string
  subject: string
  description: string
  memberCount: number
  isMember: boolean
  role: 'MEMBER' | 'OWNER'
  isPrivate: boolean
}

type DemoStudent = DemoProfile & { id: number }

type DemoState = {
  profile: DemoProfile
  groups: DemoGroup[]
  students: DemoStudent[]
  connections: {
    incoming: DemoStudent[]
    pending: DemoStudent[]
    connected: DemoStudent[]
  }
  invitations: Array<{ id: number; group: DemoGroup; status: 'pending' | 'accepted' | 'declined' }>
  conversations: Array<{
    id: number
    participant: DemoStudent
    messages: Array<{ id: number; sender: string; content: string; sentAt: string }>
  }>
  notifications: Array<{ id: number; message: string; link?: string; read: boolean; createdAt: string }>
  resources: Array<{ id: number; title: string; subject: string; fileName: string }>
  sessions: Array<{ id: number; title: string; subject: string; startsAt: string }>
}

const DEMO_STORAGE_KEY = 'studycircle_demo_state_v1'

const defaultDemoState = (): DemoState => ({
  profile: {
    name: 'Aarav Sharma',
    email: 'aarav.sharma@university.edu',
    bio: 'Computer Science student interested in algorithms, AI, and collaborative learning.',
    interests: 'Algorithms, Machine Learning, Web Development',
    course: 'B.Tech Computer Science',
    branch: 'CSE',
    year: '3rd Year'
  },
  groups: [
    { id: 1, name: 'DSA Sprint', subject: 'Data Structures', description: 'Daily problem solving, interview prep and algorithm discussions.', memberCount: 28, isMember: true, role: 'MEMBER', isPrivate: false },
    { id: 2, name: 'AI & ML Explorers', subject: 'Machine Learning', description: 'Learn models, datasets and practical AI projects together.', memberCount: 41, isMember: true, role: 'OWNER', isPrivate: false },
    { id: 3, name: 'DBMS Revision Hub', subject: 'Database Systems', description: 'SQL practice, normalization and exam revision.', memberCount: 19, isMember: false, role: 'MEMBER', isPrivate: false },
    { id: 4, name: 'Web Dev Builders', subject: 'Web Development', description: 'Build React and Spring projects, from idea to deployment.', memberCount: 34, isMember: false, role: 'MEMBER', isPrivate: false },
    { id: 5, name: 'Calculus Crew', subject: 'Mathematics', description: 'A friendly circle for calculus concepts and practice.', memberCount: 16, isMember: false, role: 'MEMBER', isPrivate: true }
  ],
  students: [
    { id: 101, name: 'Priya Mehta', email: 'priya.mehta@university.edu', bio: 'Frontend developer and design enthusiast.', interests: 'React, UI/UX, Accessibility', course: 'B.Tech IT', branch: 'IT', year: '3rd Year' },
    { id: 102, name: 'Rohan Kumar', email: 'rohan.kumar@university.edu', bio: 'Competitive programmer and DSA mentor.', interests: 'DSA, Java, Mentoring', course: 'B.Tech CSE', branch: 'CSE', year: '4th Year' },
    { id: 103, name: 'Neha Singh', email: 'neha.singh@university.edu', bio: 'Interested in databases and cloud engineering.', interests: 'SQL, AWS, System Design', course: 'B.Tech CSE', branch: 'CSE', year: '2nd Year' }
  ],
  connections: {
    incoming: [
      { id: 102, name: 'Rohan Kumar', email: 'rohan.kumar@university.edu', bio: 'Competitive programmer and DSA mentor.', interests: 'DSA, Java', course: 'B.Tech CSE', branch: 'CSE', year: '4th Year' }
    ],
    pending: [
      { id: 103, name: 'Neha Singh', email: 'neha.singh@university.edu', bio: 'Interested in databases and cloud engineering.', interests: 'SQL, AWS', course: 'B.Tech CSE', branch: 'CSE', year: '2nd Year' }
    ],
    connected: [
      { id: 101, name: 'Priya Mehta', email: 'priya.mehta@university.edu', bio: 'Frontend developer and design enthusiast.', interests: 'React, UI/UX', course: 'B.Tech IT', branch: 'IT', year: '3rd Year' }
    ]
  },
  invitations: [
    { id: 201, group: { id: 6, name: 'Operating Systems Lab', subject: 'Operating Systems', description: 'Schedule OS lab prep and discuss memory and processes.', memberCount: 22, isMember: false, role: 'MEMBER', isPrivate: true }, status: 'pending' },
    { id: 202, group: { id: 7, name: 'Placement Prep', subject: 'Career', description: 'Mocks, aptitude and technical interview practice.', memberCount: 55, isMember: false, role: 'MEMBER', isPrivate: false }, status: 'pending' }
  ],
  conversations: [
    {
      id: 301,
      participant: { id: 101, name: 'Priya Mehta', email: 'priya.mehta@university.edu', bio: 'Frontend developer and design enthusiast.', interests: 'React, UI/UX', course: 'B.Tech IT', branch: 'IT', year: '3rd Year' },
      messages: [
        { id: 1, sender: 'Priya Mehta', content: 'I added the React notes for the next study session.', sentAt: '2026-12-11T09:30:00' },
        { id: 2, sender: 'Aarav Sharma', content: 'Great! I will review them before 6 PM.', sentAt: '2026-12-11T09:35:00' }
      ]
    }
  ],
  notifications: [
    { id: 401, message: 'Priya accepted your connection request', link: '/connections', read: false, createdAt: '2026-12-11T10:10:00' },
    { id: 402, message: 'New invitation: Operating Systems Lab', link: '/invitations', read: false, createdAt: '2026-12-11T09:20:00' },
    { id: 403, message: 'AI & ML Explorers has a new resource', link: '/resources', read: true, createdAt: '2026-12-10T18:45:00' }
  ],
  resources: [
    { id: 501, title: 'Dynamic Programming Cheatsheet', subject: 'Data Structures', fileName: 'dp-cheatsheet.pdf' },
    { id: 502, title: 'DBMS Normalization Notes', subject: 'Database Systems', fileName: 'normalization-notes.pdf' },
    { id: 503, title: 'React Hooks Quick Reference', subject: 'Web Development', fileName: 'react-hooks.txt' }
  ],
  sessions: [
    { id: 601, title: 'Graph Algorithms Review', subject: 'Data Structures', startsAt: '2026-12-14T18:00:00' },
    { id: 602, title: 'SQL Query Practice', subject: 'Database Systems', startsAt: '2026-12-16T17:30:00' }
  ]
})

function loadDemoState(): DemoState {
  try {
    const saved = localStorage.getItem(DEMO_STORAGE_KEY)
    return saved ? { ...defaultDemoState(), ...JSON.parse(saved) } : defaultDemoState()
  } catch {
    return defaultDemoState()
  }
}

function resetDemoState() {
  const next = defaultDemoState()
  localStorage.setItem(DEMO_STORAGE_KEY, JSON.stringify(next))
  return next
}

function initials(name: string) {
  return name.split(/\s+/).slice(0, 2).map(part => part[0]?.toUpperCase()).join('')
}

export function DemoApp({ onExit }: { onExit: () => void }) {
  const [demo, setDemo] = useState<DemoState>(() => loadDemoState())

  const save = (next: DemoState) => {
    setDemo(next)
    localStorage.setItem(DEMO_STORAGE_KEY, JSON.stringify(next))
  }

  const nav = useNavigate()
  const reset = () => {
    if (window.confirm('Reset all demo changes to the original sample data?')) {
      save(resetDemoState())
      nav('/')
    }
  }

  const navItems = [
    [LayoutDashboard, '/', 'Dashboard'],
    [UserRound, '/find-students', 'Discover students'],
    [Users, '/connections', 'Connections'],
    [MessageCircle, '/messages', 'Messages'],
    [Users, '/groups', 'Study groups'],
    [Users, '/invitations', 'Invitations'],
    [FolderOpen, '/resources', 'Resources'],
    [CalendarDays, '/sessions', 'Study sessions'],
    [Bell, '/notifications', 'Notifications'],
    [Settings, '/profile', 'Profile']
  ] as const

  return (
    <div className="app-shell">
      <aside className="sidebar">
        <div className="brand"><span className="brand-icon"><GraduationCap /></span>StudyCircle</div>
        <div className="workspace">
          <div className="avatar">{initials(demo.profile.name)}</div>
          <div><b>{demo.profile.name}</b><small>Student workspace</small></div>
        </div>
        <div className="nav-label">DEMO WORKSPACE</div>
        {navItems.map(([Icon, path, label]) => (
          <Link key={label} className="nav-item" to={path}><Icon size={18} />{label}</Link>
        ))}
        <div className="sidebar-bottom">
          <button className="nav-item" onClick={reset}><Trash2 size={18} />Reset demo data</button>
          <button className="nav-item" onClick={onExit}><LogOut size={18} />Exit demo</button>
        </div>
      </aside>

      <main className="main">
        <header className="topbar">
          <div><div className="eyebrow">STUDENT WORKSPACE</div><h2>StudyCircle</h2></div>
          <div className="top-right">
            <span className="demo-badge">DEMO MODE</span>
            <span className="status-dot" /> Sample data
            <Link to="/profile" className="avatar">{initials(demo.profile.name)}</Link>
          </div>
        </header>

        <Routes>
          <Route path="/" element={<DemoDashboard demo={demo} />} />
          <Route path="/groups" element={<DemoGroups demo={demo} save={save} />} />
          <Route path="/invitations" element={<DemoInvitations demo={demo} save={save} />} />
          <Route path="/find-students" element={<DemoStudents demo={demo} save={save} />} />
          <Route path="/connections" element={<DemoConnections demo={demo} save={save} />} />
          <Route path="/messages" element={<DemoMessages demo={demo} save={save} />} />
          <Route path="/resources" element={<DemoResources demo={demo} save={save} />} />
          <Route path="/sessions" element={<DemoSessions demo={demo} save={save} />} />
          <Route path="/notifications" element={<DemoNotifications demo={demo} save={save} />} />
          <Route path="/profile" element={<DemoProfile demo={demo} save={save} />} />
        </Routes>
      </main>
    </div>
  )
}

function DemoDashboard({ demo }: { demo: DemoState }) {
  const nav = useNavigate()
  const unread = demo.notifications.filter(item => !item.read).length
  const joined = demo.groups.filter(group => group.isMember)
  return (
    <>
      <section className="welcome">
        <div><div className="eyebrow light">YOUR COMMUNITY, YOUR MOMENTUM</div><h1>Learn together.</h1><p>Explore StudyCircle with realistic sample data.</p></div>
        <button className="white-btn" onClick={() => nav('/groups')}><Plus size={17} />Explore groups</button>
      </section>
      <div className="stat-grid">
        <div className="stat"><div className="stat-icon"><Users /></div><div><small>Study groups</small><b>{joined.length}</b></div></div>
        <div className="stat"><div className="stat-icon"><UserRound /></div><div><small>Connections</small><b>{demo.connections.connected.length}</b></div></div>
        <div className="stat"><div className="stat-icon"><Bell /></div><div><small>Unread notices</small><b>{unread}</b></div></div>
      </div>
      <div className="section-head"><h3>Your study groups</h3><Link className="text-btn" to="/groups">Explore groups →</Link></div>
      <DemoGroupGrid groups={joined} demo={demo} save={() => {}} />
    </>
  )
}

function DemoGroupGrid({ groups, demo, save }: { groups: DemoGroup[]; demo: DemoState; save: (next: DemoState) => void }) {
  const nav = useNavigate()
  const join = (group: DemoGroup) => {
    save({
      ...demo,
      groups: demo.groups.map(item => item.id === group.id ? { ...item, isMember: true, memberCount: item.memberCount + 1 } : item)
    })
  }
  if (!groups.length) return <div className="empty"><Users /><h3>No groups yet</h3></div>
  return (
    <div className="group-grid">
      {groups.map(group => (
        <article className="group-card" key={group.id}>
          <div className="group-symbol"><BookOpen /></div>
          <div className="tag">{group.subject} · {group.memberCount} members</div>
          <h3>{group.name}</h3><p>{group.description}</p>
          <div className="card-foot"><small>{group.isPrivate ? 'Invitation-only' : 'Public'}</small>
            <button className="outline-btn" onClick={() => group.isMember ? nav('/groups') : join(group)}>{group.isMember ? 'Open' : 'Join group'}</button>
          </div>
        </article>
      ))}
    </div>
  )
}

function DemoGroups({ demo, save }: { demo: DemoState; save: (next: DemoState) => void }) {
  const [q, setQ] = useState('')
  const [name, setName] = useState('')
  const [subject, setSubject] = useState('')
  const [description, setDescription] = useState('')
  const [isPrivate, setIsPrivate] = useState(false)
  const create = (e: FormEvent) => {
    e.preventDefault()
    if (!name.trim() || !subject.trim()) return
    const id = Math.max(0, ...demo.groups.map(group => group.id)) + 1
    save({
      ...demo,
      groups: [...demo.groups, {
        id,
        name: name.trim(),
        subject: subject.trim(),
        description: description.trim() || 'A new StudyCircle learning community.',
        memberCount: 1,
        isMember: true,
        role: 'OWNER',
        isPrivate
      }]
    })
    setName('')
    setSubject('')
    setDescription('')
  }
  const join = (group: DemoGroup) => {
    save({
      ...demo,
      groups: demo.groups.map(item => item.id === group.id
        ? { ...item, isMember: true, memberCount: item.memberCount + 1 }
        : item)
    })
  }
  const filtered = demo.groups.filter(group =>
    (group.name + ' ' + group.subject).toLowerCase().includes(q.toLowerCase())
  )

  return (
    <>
      <div className="section-head"><div><h3>Find your study circle</h3><p className="muted">Discover groups or create a space of your own.</p></div></div>
      <div className="two-col">
        <section className="panel">
          <h3>Create a group</h3>
          <form className="stack" onSubmit={create}>
            <label>Name<input required value={name} onChange={e => setName(e.target.value)} /></label>
            <label>Subject<input required value={subject} onChange={e => setSubject(e.target.value)} /></label>
            <label>Description<textarea value={description} onChange={e => setDescription(e.target.value)} /></label>
            <label><input type="checkbox" checked={isPrivate} onChange={e => setIsPrivate(e.target.checked)} />Invitation-only group</label>
            <button className="primary">Create group</button>
          </form>
        </section>
        <section>
          <div className="search"><Search /><input placeholder="Search groups or subjects..." value={q} onChange={e => setQ(e.target.value)} /></div>
          <div className="group-grid">
            {filtered.map(group => (
              <article className="group-card" key={group.id}>
                <div className="group-symbol"><BookOpen /></div>
                <div className="tag">{group.subject} · {group.memberCount} members</div>
                <h3>{group.name}</h3><p>{group.description}</p>
                <div className="card-foot"><small>{group.isPrivate ? 'Invitation-only' : 'Public'}</small>
                  <button className="outline-btn" onClick={() => join(group)} disabled={group.isMember}>
                    {group.isMember ? 'Joined' : 'Join group'}
                  </button>
                </div>
              </article>
            ))}
          </div>
        </section>
      </div>
    </>
  )
}

function DemoInvitations({ demo, save }: { demo: DemoState; save: (next: DemoState) => void }) {
  const respond = (id: number, status: 'accepted' | 'declined') => {
    const invitation = demo.invitations.find(item => item.id === id)
    if (!invitation) return
    const accepted = status === 'accepted'
    save({
      ...demo,
      invitations: demo.invitations.map(item => item.id === id ? { ...item, status } : item),
      groups: accepted
        ? demo.groups.map(group => group.id === invitation.group.id
          ? { ...group, isMember: true, memberCount: group.memberCount + 1 }
          : group).concat(demo.groups.some(group => group.id === invitation.group.id)
          ? []
          : [{ ...invitation.group, isMember: true, memberCount: invitation.group.memberCount + 1 }])
        : demo.groups
    })
  }
  const pending = demo.invitations.filter(item => item.status === 'pending')
  return (
    <section className="panel">
      <div className="section-head"><h3>Group invitations</h3><span className="count-badge">{pending.length}</span></div>
      {pending.length ? pending.map(invitation => (
        <div className="resource" key={invitation.id}>
          <Users />
          <div><b>{invitation.group.name}</b><small>{invitation.group.subject} · {invitation.group.memberCount} members</small></div>
          <button className="primary" onClick={() => respond(invitation.id, 'accepted')}>Accept</button>
          <button className="outline-btn danger" onClick={() => respond(invitation.id, 'declined')}>Decline</button>
        </div>
      )) : <div className="empty"><Users /><h3>No pending invitations</h3></div>}
    </section>
  )
}

function DemoStudents({ demo, save }: { demo: DemoState; save: (next: DemoState) => void }) {
  const [q, setQ] = useState('')
  const filtered = demo.students.filter(student =>
    (student.name + ' ' + student.email + ' ' + student.course).toLowerCase().includes(q.toLowerCase())
  )
  const connect = (student: DemoStudent) => {
    if (demo.connections.pending.some(item => item.id === student.id)) return
    save({ ...demo, connections: { ...demo.connections, pending: [...demo.connections.pending, student] } })
  }
  return (
    <>
      <div className="section-head"><div><h3>Discover students</h3><p className="muted">Find study partners across campus.</p></div></div>
      <div className="search"><Search /><input aria-label="Search students" placeholder="Search students..." value={q} onChange={e => setQ(e.target.value)} /></div>
      <div className="student-grid">
        {filtered.map(student => {
          const pending = demo.connections.pending.some(item => item.id === student.id)
          const connected = demo.connections.connected.some(item => item.id === student.id)
          return (
            <article className="group-card" key={student.id}>
              <div className="avatar">{initials(student.name)}</div><h3>{student.name}</h3>
              <p className="student-email">{student.email}</p><p>{student.course} · {student.year}</p><p>{student.bio}</p>
              <button className="primary" disabled={pending || connected} onClick={() => connect(student)}>
                {connected ? 'Connected' : pending ? 'Request pending' : 'Connect'}
              </button>
            </article>
          )
        })}
      </div>
    </>
  )
}

function DemoConnections({ demo, save }: { demo: DemoState; save: (next: DemoState) => void }) {
  const accept = (student: DemoStudent) => {
    save({
      ...demo,
      connections: {
        incoming: demo.connections.incoming.filter(item => item.id !== student.id),
        pending: demo.connections.pending,
        connected: [...demo.connections.connected, student]
      }
    })
  }
  const decline = (student: DemoStudent) => {
    save({ ...demo, connections: { ...demo.connections, incoming: demo.connections.incoming.filter(item => item.id !== student.id) } })
  }
  return (
    <>
      <div className="section-head"><div><h3>My connections</h3><p className="muted">Manage requests and connected students.</p></div></div>
      <div className="two-col">
        <section className="panel"><h3>Incoming requests</h3>
          {demo.connections.incoming.length ? demo.connections.incoming.map(student => (
            <div className="resource" key={student.id}><div><b>{student.name}</b><small>{student.course}</small></div><button className="primary" onClick={() => accept(student)}>Accept</button><button className="outline-btn danger" onClick={() => decline(student)}>Decline</button></div>
          )) : <div className="empty">No incoming requests</div>}
        </section>
        <section className="panel"><h3>Pending requests</h3>
          {demo.connections.pending.length ? demo.connections.pending.map(student => (
            <div className="resource" key={student.id}><div><b>{student.name}</b><small>Request sent</small></div></div>
          )) : <div className="empty">No pending requests</div>}
        </section>
      </div>
      <section className="panel"><h3>Connected students</h3>
        {demo.connections.connected.length ? demo.connections.connected.map(student => (
          <div className="resource" key={student.id}><div className="avatar">{initials(student.name)}</div><div><b>{student.name}</b><small>{student.email}</small></div></div>
        )) : <div className="empty">Connections you accept will appear here</div>}
      </section>
    </>
  )
}

function DemoMessages({ demo, save }: { demo: DemoState; save: (next: DemoState) => void }) {
  const [active, setActive] = useState<number>(demo.conversations[0]?.id || 0)
  const [content, setContent] = useState('')
  const conversation = demo.conversations.find(item => item.id === active)
  const send = (e: FormEvent) => {
    e.preventDefault()
    if (!conversation || !content.trim()) return
    save({
      ...demo,
      conversations: demo.conversations.map(item => item.id === active
        ? { ...item, messages: [...item.messages, {
          id: Date.now(), sender: demo.profile.name, content: content.trim(), sentAt: new Date().toISOString()
        }] }
        : item)
    })
    setContent('')
  }
  return (
    <div className="two-col">
      <section className="panel"><h3>Messages</h3>
        {demo.conversations.map(item => (
          <button key={item.id} className={'conversation ' + (active === item.id ? 'active' : '')} onClick={() => setActive(item.id)}>
            <b>{item.participant.name}</b><small>{item.messages[item.messages.length - 1]?.content}</small>
          </button>
        ))}
      </section>
      <section className="panel">
        <div className="section-head"><h3>{conversation?.participant.name || 'Private chat'}</h3><small className="connected">Demo chat</small></div>
        <div className="messages">
          {conversation?.messages.map(message => (
            <div className="message" key={message.id}><b>{message.sender}</b><p>{message.content}</p><small>{new Date(message.sentAt).toLocaleString()}</small></div>
          ))}
        </div>
        {conversation && (
          <form className="send-row" onSubmit={send}>
            <textarea rows={1} value={content} onChange={e => setContent(e.target.value)} placeholder="Write a message..." />
            <button className="primary" disabled={!content.trim()}>Send</button>
          </form>
        )}
      </section>
    </div>
  )
}

function DemoNotifications({ demo, save }: { demo: DemoState; save: (next: DemoState) => void }) {
  const nav = useNavigate()
  const unreadCount = demo.notifications.filter(item => !item.read).length
  const read = (id: number, link?: string) => {
    save({ ...demo, notifications: demo.notifications.map(item => item.id === id ? { ...item, read: true } : item) })
    if (link) nav(link)
  }
  return (
    <section className="panel">
      <div className="section-head">
        <h3>Notifications <span className="count-badge">{unreadCount}</span></h3>
        <button className="text-btn" disabled={!unreadCount} onClick={() => save({
          ...demo,
          notifications: demo.notifications.map(item => ({ ...item, read: true }))
        })}>Mark all as read</button>
      </div>
      {demo.notifications.map(item => (
        <button className={'notification ' + (item.read ? '' : 'unread')} key={item.id} onClick={() => read(item.id, item.link)}>
          <Bell /><div><b>{item.message}</b><small>{new Date(item.createdAt).toLocaleString()}</small></div>
        </button>
      ))}
    </section>
  )
}

function DemoResources({ demo, save }: { demo: DemoState; save: (next: DemoState) => void }) {
  const [title, setTitle] = useState('')
  const [subject, setSubject] = useState('')
  const add = (e: FormEvent) => {
    e.preventDefault()
    if (!title.trim() || !subject.trim()) return
    save({
      ...demo,
      resources: [...demo.resources, {
        id: Date.now(),
        title: title.trim(),
        subject: subject.trim(),
        fileName: 'demo-resource.txt'
      }]
    })
    setTitle('')
    setSubject('')
  }
  const download = (resource: DemoState['resources'][number]) => {
    const blob = new Blob([`StudyCircle demo resource\n\n${resource.title}\nSubject: ${resource.subject}`], { type: 'text/plain' })
    const url = URL.createObjectURL(blob)
    const anchor = document.createElement('a')
    anchor.href = url
    anchor.download = resource.fileName.endsWith('.pdf') ? resource.fileName.replace(/\.pdf$/, '.txt') : resource.fileName
    anchor.click()
    URL.revokeObjectURL(url)
  }
  return (
    <div className="two-col">
      <section className="panel"><h3>Add a demo resource</h3><p className="muted">This change stays in localStorage only.</p>
        <form className="stack" onSubmit={add}>
          <label>Title<input required value={title} onChange={e => setTitle(e.target.value)} /></label>
          <label>Subject<input required value={subject} onChange={e => setSubject(e.target.value)} /></label>
          <button className="primary">Add resource</button>
        </form>
      </section>
      <section className="panel"><h3>Resource library</h3>
        {demo.resources.map(resource => (
          <div className="resource" key={resource.id}><FolderOpen /><div><b>{resource.title}</b><small>{resource.subject} · {resource.fileName}</small></div><button className="text-btn" onClick={() => download(resource)}>Download</button></div>
        ))}
      </section>
    </div>
  )
}

function DemoSessions({ demo, save }: { demo: DemoState; save: (next: DemoState) => void }) {
  const [title, setTitle] = useState('')
  const [subject, setSubject] = useState('')
  const [date, setDate] = useState('')
  const [error, setError] = useState('')
  const create = (e: FormEvent) => {
    e.preventDefault()
    if (!title.trim() || !subject.trim() || !date) return
    if (new Date(date).getTime() <= Date.now()) {
      setError('Please select a future date and time')
      return
    }
    save({ ...demo, sessions: [...demo.sessions, { id: Date.now(), title: title.trim(), subject: subject.trim(), startsAt: new Date(date).toISOString() }] })
    setTitle('')
    setSubject('')
    setDate('')
    setError('')
  }
  return (
    <div className="two-col">
      <section className="panel"><h3>Plan a study session</h3>
        <form className="stack" onSubmit={create}>
          <label>Session title<input required value={title} onChange={e => setTitle(e.target.value)} /></label>
          <label>Subject<input required value={subject} onChange={e => setSubject(e.target.value)} /></label>
          <label>Date and time<input required type="datetime-local" value={date} onChange={e => setDate(e.target.value)} /></label>
          {error && <div className="error">{error}</div>}<button className="primary">Create session</button>
        </form>
      </section>
      <section className="panel"><h3>Upcoming sessions</h3>
        {demo.sessions.map(session => (
          <div className="resource" key={session.id}><CalendarDays /><div><b>{session.title}</b><small>{session.subject} · {new Date(session.startsAt).toLocaleString()}</small></div></div>
        ))}
      </section>
    </div>
  )
}

function DemoProfile({ demo, save }: { demo: DemoState; save: (next: DemoState) => void }) {
  const [form, setForm] = useState<DemoProfile>(demo.profile)
  const [message, setMessage] = useState('')
  const submit = (e: FormEvent) => {
    e.preventDefault()
    save({ ...demo, profile: form })
    setMessage('Demo profile saved locally')
  }
  return (
    <section className="panel profile-panel"><h3>Student profile</h3>
      <form className="stack" onSubmit={submit}>
        <label>Full name<input value={form.name} onChange={e => setForm({ ...form, name: e.target.value })} /></label>
        <label>Email address<input value={form.email} readOnly /></label>
        <label>Bio<textarea value={form.bio} onChange={e => setForm({ ...form, bio: e.target.value })} /></label>
        <label>Interests<textarea value={form.interests} onChange={e => setForm({ ...form, interests: e.target.value })} /></label>
        <label>Course<input value={form.course} onChange={e => setForm({ ...form, course: e.target.value })} /></label>
        <label>Branch<input value={form.branch} onChange={e => setForm({ ...form, branch: e.target.value })} /></label>
        <label>Year<input value={form.year} onChange={e => setForm({ ...form, year: e.target.value })} /></label>
        {message && <div className="success-message">{message}</div>}
        <button className="primary">Save demo profile</button>
      </form>
    </section>
  )
}
