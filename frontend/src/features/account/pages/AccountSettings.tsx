import { useEffect, useState, type FormEvent } from "react";
import { useSearchParams } from "react-router-dom";
import { CircleCheck, KeyRound, UserRound } from "lucide-react";
import Button from "../../../shared/components/Button";
import TextInput from "../../../shared/components/TextInput";
import StatusPage from "../../../shared/components/StatusPage";
import { changeSignIn, fetchAccount, saveName } from "../services/account";
import type { Account, Provider } from "../types/Account";
import "../styles/AccountSettings.css";

export default function AccountSettings() {
  const [params, setParams] = useSearchParams();
  const [result] = useState(params.get("signIn"));
  const [account, setAccount] = useState<Account>();
  const [failed, setFailed] = useState(false);

  useEffect(() => {
    if (params.has("signIn")) setParams({}, { replace: true });
  }, [params, setParams]);

  useEffect(() => {
    let active = true;
    fetchAccount().then(data => { if (active) setAccount(data); })
      .catch(() => { if (active) setFailed(true); });
    return () => { active = false; };
  }, []);

  if (failed) return <StatusPage title="Unable to load account settings" tone="error" />;
  if (!account) return <StatusPage title="Loading account settings" tone="loading" />;

  return (
    <div className="account-settings sunset-page">
      <header className="sunset-heading sunset-surface">
        <h1>Account settings</h1>
        <p>Manage your name and how you sign in to Identity Platform.</p>
      </header>
      <div className="account-panels">
        <Profile account={account} onSave={setAccount} />
        <SignIn account={account} result={result} />
      </div>
    </div>
  );
}

function Profile({ account, onSave }: { account: Account; onSave: (updated: Account) => void }) {
  const [firstName, setFirst] = useState(account.firstName);
  const [lastName, setLast] = useState(account.lastName);
  const [state, setState] = useState("idle");
  const changed = firstName.trim() !== account.firstName || lastName.trim() !== account.lastName;
  const saving = state === "saving";
  const saved = state === "saved" && !changed;

  useEffect(() => {
    if (state !== "saved") return;
    const timer = window.setTimeout(() => setState("idle"), 2200);
    return () => window.clearTimeout(timer);
  }, [state]);

  async function submit(event: FormEvent) {
    event.preventDefault();
    const name = { firstName: firstName.trim(), lastName: lastName.trim() };
    setState("saving");
    try {
      await saveName(name);
      onSave({ ...account, ...name });
      setFirst(name.firstName);
      setLast(name.lastName);
      setState("saved");
    } catch {
      setState("error");
    }
  }

  return (
    <form className="account-panel sunset-surface" onSubmit={submit}>
      <h2><UserRound size={18} />Personal details</h2>
      <div className="account-names">
        <TextInput label="First name" value={firstName} onChange={setFirst} autoComplete="given-name" required maxLength={100} disabled={saving} />
        <TextInput label="Last name" value={lastName} onChange={setLast} autoComplete="family-name" required maxLength={100} disabled={saving} />
      </div>
      <div className="account-actions">
        <Button type="submit" aria-live="polite" variant={saved ? "saved" : "primary"} disabled={saving || !changed || !firstName.trim() || !lastName.trim()}>
          {saved ? <><CircleCheck size={15} />Saved</> : saving ? "Saving..." : "Save name"}
        </Button>
        {state === "error" && <span role="alert">Couldn?t save your name. Try again.</span>}
      </div>
    </form>
  );
}

function SignIn({ account, result }: { account: Account; result: string | null }) {
  const [method, setMethod] = useState<Provider>(account.provider);
  const [password, setPassword] = useState("");
  const [confirmation, setConfirmation] = useState("");
  const [busy, setBusy] = useState(false);
  const [error, setError] = useState(result === "failed" ? "Sign-in method unchanged. Confirm the Google account that matches your account email." : "");
  const changing = method !== account.provider;
  const internal = method === "INTERNAL";
  const mismatch = internal && confirmation.length > 0 && password !== confirmation;

  function select(provider: Provider) {
    setMethod(provider);
    setPassword("");
    setConfirmation("");
    setError("");
  }

  async function submit(event: FormEvent) {
    event.preventDefault();
    if (!changing || mismatch || busy) return;
    setBusy(true);
    setError("");
    try {
      const url = await changeSignIn(internal
        ? { provider: "INTERNAL", password, confirmPassword: confirmation }
        : { provider: "GOOGLE", currentPassword: password });
      window.location.assign(url ?? "?signIn=updated");
    } catch (failure) {
      setError(failure instanceof Error ? failure.message : "Unable to change your sign-in method.");
      setBusy(false);
    }
  }

  return (
    <form className="account-panel sunset-surface" onSubmit={submit}>
      <h2><KeyRound size={18} />Sign-in method</h2>
      <TextInput label="Account email" value={account.email} type="email" autoComplete="username" readOnly />
      <div className="account-methods" role="group" aria-label="Sign-in method">
        <button type="button" disabled={busy} aria-pressed={internal} onClick={() => select("INTERNAL")}>Email and password</button>
        <button type="button" disabled={busy} aria-pressed={!internal} onClick={() => select("GOOGLE")}>Google</button>
      </div>
      {changing && <>
        <TextInput key={method} label={internal ? "New password" : "Current password"} type="password"
          autoComplete={internal ? "new-password" : "current-password"} value={password} required disabled={busy}
          onChange={value => { setPassword(value); setError(""); }} />
        {internal && <TextInput label="Re-enter password" type="password" autoComplete="new-password" value={confirmation}
          onChange={setConfirmation} required disabled={busy} error={mismatch ? "Passwords do not match." : undefined} />}
        <p>{internal ? "Saving this password replaces Google sign-in for this account."
          : "Choose the Google account matching this email. Google will replace your password sign-in."}</p>
      </>}
      {(changing || error) && (
        <div className="account-actions flex-wrap">
          {changing && (
            <Button type="submit" disabled={busy || mismatch}>
              {internal ? (busy ? "Saving..." : "Save password") : (busy ? "Connecting..." : "Continue with Google")}
            </Button>
          )}
          {error && <span role="alert">{error}</span>}
        </div>
      )}
      {!changing && result === "updated" && <span role="status"><CircleCheck size={15} />Sign-in method updated</span>}
    </form>
  );
}
