// An R2 binding covers the entire bucket, including APKs. Never trust a key
// loaded from a database without verifying it belongs to our avatar namespace.
const avatarKey=/^(?:cinvo\/avatar\/(?:google|uploads)\/|avatar-pending\/)[a-f0-9]{8}-[a-f0-9]{4}-4[a-f0-9]{3}-[89ab][a-f0-9]{3}-[a-f0-9]{12}\.webp$/;
export function isManagedAvatarKey(value){return typeof value==='string'&&avatarKey.test(value)}
