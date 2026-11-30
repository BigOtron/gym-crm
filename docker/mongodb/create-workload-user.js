const database = process.env.WORKLOAD_DB;
db.getSiblingDB(database).createUser({
  user: process.env.WORKLOAD_DB_USER,
  pwd: process.env.WORKLOAD_DB_PASSWORD,
  roles: [
    { role: 'readWrite', db: database },
    { role: 'dbAdmin', db: database }
  ]
});
print(`Created user ${process.env.WORKLOAD_DB_USER} for database ${database}`);
