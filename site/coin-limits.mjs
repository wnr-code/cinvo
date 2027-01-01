// Fixed ten-minute windows. Fail closed if the database is unavailable.
export async function takeCoinLimit(db,account,action,max,now=Date.now()){
 const bucket=Math.floor(now/600000);
 const row=await db.prepare('INSERT INTO cinvo_feature_limits(account_key,action,bucket,count) VALUES(?,?,?,1) ON CONFLICT(account_key,action,bucket) DO UPDATE SET count=count+1 WHERE count<? RETURNING count').bind(account,action,bucket,max).first();
 return !!row;
}
