CREATE TABLE users (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 name VARCHAR(160) NOT NULL, email VARCHAR(255) NOT NULL, phone VARCHAR(32) NOT NULL,
 kyc_status VARCHAR(16) NOT NULL DEFAULT 'pending'
   CHECK (kyc_status IN ('pending','verified','rejected')),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE UNIQUE INDEX users_email_lower_uq ON users(lower(email));
CREATE UNIQUE INDEX users_phone_uq ON users(phone);

CREATE TABLE accounts (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 user_id BIGINT REFERENCES users(id),
 kind VARCHAR(24) NOT NULL CHECK(kind IN ('user_wallet','cash_in','cash_out','fee_revenue')),
 name VARCHAR(120) NOT NULL, currency CHAR(3) NOT NULL DEFAULT 'INR' CHECK(currency='INR'),
 balance BIGINT NOT NULL DEFAULT 0,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 CONSTRAINT account_owner_kind_ck CHECK ((kind='user_wallet')=(user_id IS NOT NULL)),
 CONSTRAINT wallet_no_overdraft_ck CHECK(kind<>'user_wallet' OR balance>=0)
);
CREATE UNIQUE INDEX wallet_name_uq ON accounts(user_id,name) WHERE user_id IS NOT NULL;
CREATE INDEX accounts_user_idx ON accounts(user_id);

CREATE TABLE transfers (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 type VARCHAR(24) NOT NULL CHECK(type IN ('topup','peer_transfer','withdrawal','fee','reversal')),
 status VARCHAR(20) NOT NULL CHECK(status IN ('pending','held','completed','rejected','reversed')),
 amount BIGINT NOT NULL CHECK(amount>0),
 source_account_id BIGINT NOT NULL REFERENCES accounts(id),
 dest_account_id BIGINT NOT NULL REFERENCES accounts(id),
 note TEXT, reversed_transfer_id BIGINT REFERENCES transfers(id),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(), completed_at TIMESTAMPTZ,
 CHECK(source_account_id<>dest_account_id)
);
CREATE INDEX transfers_source_time_idx ON transfers(source_account_id,created_at DESC);
CREATE INDEX transfers_recipient_idx ON transfers(source_account_id,dest_account_id) WHERE status='completed';

CREATE TABLE ledger_entries (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 transfer_id BIGINT NOT NULL REFERENCES transfers(id),
 account_id BIGINT NOT NULL REFERENCES accounts(id),
 direction VARCHAR(8) NOT NULL CHECK(direction IN ('debit','credit')),
 amount BIGINT NOT NULL CHECK(amount>0), created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE INDEX ledger_statement_idx ON ledger_entries(account_id,created_at DESC,id DESC);
CREATE INDEX ledger_transfer_idx ON ledger_entries(transfer_id);

CREATE FUNCTION reject_ledger_mutation() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN RAISE EXCEPTION 'ledger_entries are append-only; post a reversal'; END $$;
CREATE TRIGGER ledger_append_only BEFORE UPDATE OR DELETE ON ledger_entries
 FOR EACH ROW EXECUTE FUNCTION reject_ledger_mutation();

CREATE FUNCTION check_transfer_balanced() RETURNS trigger LANGUAGE plpgsql AS $$
DECLARE d BIGINT; c BIGINT;
BEGIN
 SELECT COALESCE(sum(amount) FILTER(WHERE direction='debit'),0),
        COALESCE(sum(amount) FILTER(WHERE direction='credit'),0)
 INTO d,c FROM ledger_entries WHERE transfer_id=NEW.transfer_id;
 IF d<>c THEN RAISE EXCEPTION 'unbalanced transfer %: debit %, credit %',NEW.transfer_id,d,c; END IF;
 RETURN NULL;
END $$;
CREATE CONSTRAINT TRIGGER ledger_balance_deferred AFTER INSERT ON ledger_entries
 DEFERRABLE INITIALLY DEFERRED FOR EACH ROW EXECUTE FUNCTION check_transfer_balanced();

CREATE TABLE idempotency_keys (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 owner_id BIGINT NOT NULL, idempotency_key UUID NOT NULL,
 request_hash CHAR(64) NOT NULL, response_status INT, response_body JSONB,
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(),
 UNIQUE(owner_id,idempotency_key)
);
CREATE TABLE risk_rules (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY, rule_name VARCHAR(64) UNIQUE NOT NULL,
 enabled BOOLEAN NOT NULL DEFAULT true, threshold BIGINT NOT NULL,
 action VARCHAR(12) NOT NULL CHECK(action IN ('hold','flag'))
);
INSERT INTO risk_rules(rule_name,threshold,action) VALUES
 ('large_amount',500000,'hold'),('velocity_10m',5,'flag'),
 ('new_recipient_large',200000,'hold') ON CONFLICT DO NOTHING;
CREATE TABLE risk_flags (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 transfer_id BIGINT NOT NULL REFERENCES transfers(id),
 rule_name VARCHAR(64) NOT NULL, explanation TEXT,
 label VARCHAR(20) CHECK(label IN ('likely_ok','review','likely_fraud')),
 created_at TIMESTAMPTZ NOT NULL DEFAULT now(), UNIQUE(transfer_id,rule_name)
);
CREATE TABLE transfer_audit_log (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 transfer_id BIGINT NOT NULL REFERENCES transfers(id), old_status VARCHAR(20),
 new_status VARCHAR(20) NOT NULL, changed_by VARCHAR(120) NOT NULL DEFAULT 'system',
 reason TEXT, changed_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE FUNCTION audit_transfer_status() RETURNS trigger LANGUAGE plpgsql AS $$
BEGIN
 IF OLD.status IS DISTINCT FROM NEW.status THEN
  INSERT INTO transfer_audit_log(transfer_id,old_status,new_status,changed_by,reason)
  VALUES(NEW.id,OLD.status,NEW.status,COALESCE(current_setting('app.actor',true),'system'),
         current_setting('app.reason',true));
 END IF;
 RETURN NEW;
END $$;
CREATE TRIGGER transfer_status_audit AFTER UPDATE OF status ON transfers
 FOR EACH ROW EXECUTE FUNCTION audit_transfer_status();

CREATE TABLE reconciliation_runs (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 started_at TIMESTAMPTZ NOT NULL DEFAULT now(), ended_at TIMESTAMPTZ,
 status VARCHAR(24) NOT NULL, checks_run INT NOT NULL DEFAULT 0, problem_count INT NOT NULL DEFAULT 0
);
CREATE TABLE reconciliation_problems (
 id BIGINT GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
 run_id BIGINT NOT NULL REFERENCES reconciliation_runs(id), check_name VARCHAR(64) NOT NULL,
 entity_id BIGINT, expected TEXT, actual TEXT, created_at TIMESTAMPTZ NOT NULL DEFAULT now()
);
CREATE TABLE job_locks(job_name VARCHAR(80) PRIMARY KEY, created_at TIMESTAMPTZ NOT NULL DEFAULT now());
INSERT INTO job_locks(job_name) VALUES('reconciliation') ON CONFLICT DO NOTHING;
