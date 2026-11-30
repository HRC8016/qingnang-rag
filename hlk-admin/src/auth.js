export const TOKEN_KEY = 'qn_admin_token'
export const USER_KEY = 'qn_admin_user'

export const ROLE_SUPER = '超级管理员'
export const ROLE_KB_ADMIN = '知识库管理员'
export const ROLE_READONLY = '只读用户'

export function getCurrentUser() {
  try {
    return JSON.parse(localStorage.getItem(USER_KEY) || '{}')
  } catch {
    return {}
  }
}

export function getCurrentRole() {
  return getCurrentUser().role || ROLE_READONLY
}

export function isSuperAdmin() {
  return getCurrentRole() === ROLE_SUPER
}

export function canWriteKb() {
  return getCurrentRole() !== ROLE_READONLY
}

export function hasRouteAccess(route) {
  const roles = route?.meta?.roles
  if (!roles || !roles.length) return true
  return roles.includes(getCurrentRole())
}

export function roleLabel(role) {
  return role || ROLE_READONLY
}
