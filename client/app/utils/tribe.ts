// Tribes: roles, what each role may do, and the shapes the server sends. The server checks every permission;
// the client only hides buttons a player can't use.

export const TRIBE_ROLES = ['FOUNDER', 'LEADER', 'DIPLOMAT', 'TRUSTED', 'MEMBER', 'RECRUIT'] as const
export type TribeRole = typeof TRIBE_ROLES[number]

export const TRIBE_PERMISSIONS = ['dissolve', 'manage', 'diplomacy', 'invite'] as const
export type TribePermission = typeof TRIBE_PERMISSIONS[number]

// Lowest role that has each permission (same as TribeRole.Permission on the server).
const MINIMUM: Record<TribePermission, TribeRole> = { dissolve: 'FOUNDER', manage: 'LEADER', diplomacy: 'DIPLOMAT', invite: 'TRUSTED' }

export function roleRank(role: TribeRole): number {
  return TRIBE_ROLES.indexOf(role)
}

export function atLeast(role: TribeRole, other: TribeRole): boolean {
  return roleRank(role) <= roleRank(other)
}

export function roleCan(role: TribeRole, permission: TribePermission): boolean {
  return atLeast(role, MINIMUM[permission])
}

// Roles `actor` may give to a member who now has `target`: only to members below them, and at most their own
// role. FOUNDER can be handed on only by the founder.
export function assignableRoles(actor: TribeRole, target: TribeRole): TribeRole[] {
  if (!roleCan(actor, 'manage') || roleRank(actor) >= roleRank(target)) return []
  return TRIBE_ROLES.filter(r => atLeast(actor, r))
}

export interface TribeRef { id: number; tag: string; name: string }
export interface TribeInfo {
  id: number
  name: string
  tag: string
  description: string
  announcement: string
  applicationsOpen: boolean
  memberCount: number
  maxMembers: number
  points: number
  rank: number
  createdAt: string
}
export interface TribeMember { playerId: number; name: string; role: TribeRole; points: number; villages: number; joinedAt: string }
export interface TribeInvite { playerId: number; playerName: string; invitedBy: string | null; createdAt: string }
export interface TribeApplication { playerId: number; playerName: string; points: number; text: string; createdAt: string }
export interface MyInvite { tribeId: number; tag: string; name: string; invitedBy: string | null; createdAt: string }
export interface MyApplication { tribeId: number; tag: string; name: string; createdAt: string }
export interface TribeEvent { id: number; kind: string; data: Record<string, string>; happenedAt: string }

export interface TribeHome {
  tribe: TribeInfo | null
  role: TribeRole | null
  permissions: TribePermission[]
  members: TribeMember[]
  invites: TribeInvite[]
  applications: TribeApplication[]
  events: TribeEvent[]
  moreEvents: boolean
  myInvites: MyInvite[]
  myApplications: MyApplication[]
}

export interface TribeProfile {
  id: number
  tag: string
  name: string
  description: string
  memberCount: number
  points: number
  rank: number
  createdAt: string
  applicationsOpen: boolean
  mine: boolean
  canApply: boolean
  applied: boolean
  invited: boolean
  members: TribeMember[]
}

export interface ForumInfo { id: number; name: string | null; defaultKey: string | null; minRole: TribeRole; threads: number; unread: number; lastAuthor: string | null; lastPostAt: string | null }
export interface LatestThread { id: number; forumId: number; title: string; lastAuthor: string; lastPostAt: string; unread: boolean }
export interface ForumList { forums: ForumInfo[]; latest: LatestThread[]; canManage: boolean }
export interface ForumThread { id: number; title: string; authorName: string; createdAt: string; lastAuthor: string; lastPostAt: string; posts: number; pinned: boolean; locked: boolean; unread: boolean }
export interface ForumPage { forum: ForumInfo; threads: ForumThread[]; page: number; total: number; canManage: boolean }
export interface ForumPost { id: number; authorId: number | null; authorName: string; body: string; createdAt: string; editedAt: string | null; canEdit: boolean }
export interface ThreadPage { forumId: number; forumName: string | null; forumKey: string | null; thread: ForumThread; posts: ForumPost[]; page: number; total: number; canReply: boolean; canManage: boolean }

export const THREADS_PAGE = 30
export const POSTS_PAGE = 30

export type RelationKind = 'ALLY' | 'NAP' | 'ENEMY'
export const RELATION_KINDS: RelationKind[] = ['ALLY', 'NAP', 'ENEMY']
export interface TribeRelation { tribe: TribeRef; kind: RelationKind; since: string }
export interface RelationRequest { tribe: TribeRef; kind: RelationKind; requestedBy: string; createdAt: string }
export interface Diplomacy { relations: TribeRelation[]; incoming: RelationRequest[]; outgoing: RelationRequest[]; canEdit: boolean }
