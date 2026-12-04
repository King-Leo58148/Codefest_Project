/**
 * True when `user` (e.g. pitch.owner, deal.investor, msg.sender) is the signed-in user `me`.
 * Compares ids: nested users are often serialized with @PublicProfile, which hides the email.
 */
export function isSameUser(user, me) {
  if (user?.id == null || me?.id == null) return false
  return String(user.id) === String(me.id)
}
