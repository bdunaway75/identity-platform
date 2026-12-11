import { useEffect, useState } from "react";
import type { FormEvent } from "react";

import Modal from "react-bootstrap/Modal";
import Button from "../../../shared/components/Button";
import TextInput from "../../../shared/components/TextInput";
import { Checkbox } from "@mantine/core";
import { createTier, fetchAdminTiers, synchronizeTiers, updateTier } from "../services/tiers";
import { createPlatformUserTier } from "../../subscriptions/types/PlatformUserTierDto";
import type { PlatformUserTierDto, PlatformUserTierResponse } from "../../subscriptions/types/PlatformUserTierDto";


const limitFields = [
    { name: "allowedNumberOfRegisteredClients", label: "Registered clients" },
    { name: "allowedNumberOfGlobalUsers", label: "Global users" },
    { name: "allowedNumberOfGlobalScopes", label: "Global scopes" },
    { name: "allowedNumberOfGlobalAuthorities", label: "Global authorities" },
] as const;

const numberFields = [
    { name: "price", label: "Monthly price (USD)" },
    ...limitFields,
] as const;

type TierDraft = Omit<PlatformUserTierDto, (typeof numberFields)[number]["name"]>
    & Record<(typeof numberFields)[number]["name"], string | number>;

function errorMessage(error: unknown, fallback: string): string {
    return error instanceof Error ? error.message : fallback;
}

function TierMessage({ message, error = false }: { message: string; error?: boolean }) {
    return (
        <div className="admin-tier-message" data-tone={error ? "error" : "success"} role={error ? "alert" : "status"}>
            {message}
        </div>
    );
}

export default function AdminTiers() {
    const [tiers, setTiers] = useState<PlatformUserTierResponse[]>([]);
    const [loading, setLoading] = useState(true);
    const [busy, setBusy] = useState(false);
    const [error, setError] = useState("");
    const [message, setMessage] = useState("");
    const [editorOpen, setEditorOpen] = useState(false);
    const [editing, setEditing] = useState<PlatformUserTierResponse | null>(null);
    const [draft, setDraft] = useState<TierDraft | null>(null);
    const [editError, setEditError] = useState("");

    useEffect(() => {
        let mounted = true;
        fetchAdminTiers()
            .then((result) => { if (mounted) setTiers(result); })
            .catch((failure) => { if (mounted) setError(errorMessage(failure, "Unable to load tiers.")); })
            .finally(() => { if (mounted) setLoading(false); });
        return () => { mounted = false; };
    }, []);

    function addTier() {
        setEditing(null);
        setDraft(createPlatformUserTier());
        setEditorOpen(true);
        setEditError("");
        setMessage("");
    }

    function editTier(tier: PlatformUserTierResponse) {
        setEditing(tier);
        setDraft({ ...tier });
        setEditorOpen(true);
        setEditError("");
        setMessage("");
    }

    function closeEditor() {
        if (!busy) {
            setEditorOpen(false);
        }
    }

    function resetEditor() {
        setEditing(null);
        setDraft(null);
        setEditError("");
    }

    async function saveTier(event: FormEvent<HTMLFormElement>) {
        event.preventDefault();
        if (!draft) return;
        const tier: PlatformUserTierDto = {
            ...draft,
            price: Number(draft.price),
            allowedNumberOfRegisteredClients: Number(draft.allowedNumberOfRegisteredClients),
            allowedNumberOfGlobalUsers: Number(draft.allowedNumberOfGlobalUsers),
            allowedNumberOfGlobalScopes: Number(draft.allowedNumberOfGlobalScopes),
            allowedNumberOfGlobalAuthorities: Number(draft.allowedNumberOfGlobalAuthorities),
        };
        if (!draft.name.trim() || numberFields.some(({ name }) =>
            String(draft[name]).trim() === "" || !Number.isInteger(tier[name]) || tier[name] < 0)) {
            setEditError("Enter a name and nonnegative whole numbers for the price and limits.");
            return;
        }
        setBusy(true);
        setEditError("");
        setError("");
        setMessage("");
        try {
            const saved = editing ? await updateTier(editing.id, tier) : await createTier(tier);
            setTiers((current) => editing
                ? current.map((tier) => tier.id === saved.id ? saved : tier)
                : [...current, saved]);
            setEditorOpen(false);
            setMessage(editing ? "Tier saved. Synchronize with Stripe to publish its changes." : "Tier added. Synchronize with Stripe to publish it.");
            await fetchAdminTiers().then(setTiers).catch((failure) => {
                setError(errorMessage(failure, "Tier saved, but the updated tiers could not be loaded."));
            });
        } catch (failure) {
            setEditError(errorMessage(failure, "Unable to save the tier."));
        } finally {
            setBusy(false);
        }
    }

    async function synchronize() {
        setBusy(true);
        setError("");
        setMessage("");
        try {
            setMessage(await synchronizeTiers());
        } catch (failure) {
            setError(errorMessage(failure, "Unable to synchronize tiers."));
        }
        try {
            setTiers(await fetchAdminTiers());
        } catch (failure) {
            setError((current) => [current, errorMessage(failure, "Unable to refresh tiers.")].filter(Boolean).join(" "));
        } finally {
            setBusy(false);
        }
    }

    const sortedTiers = [...tiers].sort((left, right) => left.price - right.price);

    return (
        <>
            <section className="admin-panel admin-tiers sunset-surface" aria-labelledby="admin-tiers-title">
                <header className="admin-panel-heading">
                    <div className="admin-kicker">Subscription tiers</div>
                    <h2 id="admin-tiers-title">Plans for your platform</h2>
                    <p>Set pricing and limits, then synchronize your changes with Stripe.</p>
                </header>
                {error && <TierMessage message={error} error />}
                {message && <TierMessage message={message} />}
                {loading ? <p className="admin-empty" role="status">Loading tiers...</p> : sortedTiers.length === 0 ? <p className="admin-empty">No subscription tiers have been added.</p> : (
                    <div className="admin-tier-grid">
                        {sortedTiers.map((tier) => (
                            <article className="admin-tier-card" key={tier.id}>
                                <div className="admin-tier-name-row">
                                    <h3>{tier.name}</h3>
                                    <span className="admin-tier-status" data-active={tier.active}>{tier.active ? "Active" : "Inactive"}</span>
                                </div>
                                <div className="admin-tier-price">
                                    {new Intl.NumberFormat("en-US", { style: "currency", currency: "USD", maximumFractionDigits: 0 }).format(tier.price)}<span>/ month</span>
                                </div>
                                <p className="admin-tier-description">{tier.description}</p>
                                <dl className="admin-tier-limits">
                                    {limitFields.map(({ name, label }) => <div key={name}><dt>{label}</dt><dd>{tier[name].toLocaleString()}</dd></div>)}
                                </dl>
                                <footer className="admin-tier-footer">
                                    <span>{tier.baseTier && "Base tier \u00b7 "}{tier.stripePriceId ? "Linked to Stripe" : "Not synchronized"}</span>
                                    <button className="admin-edit-tier" type="button" disabled={busy} onClick={() => editTier(tier)} aria-label={"Edit " + tier.name}>Edit</button>
                                </footer>
                            </article>
                        ))}
                    </div>
                )}
                <footer className="admin-tier-actions">
                    <Button variant="secondary" disabled={busy} onClick={addTier}>Add tier</Button>
                    <Button disabled={busy || loading} onClick={synchronize}>{busy && !draft ? "Synchronizing..." : "Synchronize with Stripe"}</Button>
                </footer>
            </section>
            <Modal show={editorOpen} onHide={closeEditor} onExited={resetEditor} centered scrollable dialogClassName="admin-tier-dialog" contentClassName="admin-tier-editor" aria-labelledby="tier-editor-title" aria-describedby="tier-editor-description">
                <form onSubmit={saveTier}>
                    <Modal.Header closeButton={!busy}>
                        <div>
                            <div className="admin-kicker">Subscription tier</div>
                            <Modal.Title as="h2" id="tier-editor-title">{editing ? "Edit tier" : "Add a tier"}</Modal.Title>
                            <p id="tier-editor-description">Choose what this plan includes for your platform users.</p>
                        </div>
                    </Modal.Header>
                    <Modal.Body>
                        {editError && <TierMessage message={editError} error />}
                        {draft && (
                            <fieldset className="admin-tier-fields" disabled={busy}>
                                <section className="admin-form-section" aria-labelledby="tier-details-heading">
                                    <h3 id="tier-details-heading">Tier details</h3>
                                    <div className="admin-form-grid">
                                        <TextInput label="Name" value={draft.name} onChange={(name) => setDraft({ ...draft, name })} />
                                        <TextInput label="Monthly price (USD)" type="number" min={0} step={1} value={draft.price} onChange={(value) => setDraft({ ...draft, price: value.replace(/^0+(?=\d)/, "") })} />
                                    </div>
                                    <TextInput label="Description" value={draft.description ?? ""} onChange={(description) => setDraft({ ...draft, description })} />
                                </section>
                                <section className="admin-form-section" aria-labelledby="tier-availability-heading">
                                    <h3 id="tier-availability-heading">Availability</h3>
                                    <label className="admin-tier-option">
                                        <Checkbox checked={draft.active} onChange={(event) => setDraft({ ...draft, active: event.currentTarget.checked })} />
                                        <span><strong>Active</strong><span>Available for new subscriptions after synchronizing with Stripe.</span></span>
                                    </label>
                                    <label className="admin-tier-option">
                                        <Checkbox checked={draft.baseTier} onChange={(event) => setDraft({ ...draft, baseTier: event.currentTarget.checked })} />
                                        <span><strong>Base tier</strong><span>Assigned when there is no active subscription. Selecting this replaces the current base tier.</span></span>
                                    </label>
                                </section>
                                <section className="admin-form-section" aria-labelledby="tier-limits-heading">
                                    <h3 id="tier-limits-heading">Usage limits</h3>
                                    <div className="admin-form-grid">
                                        {limitFields.map(({ name, label }) => <TextInput key={name} label={label} type="number" min={0} step={1} value={draft[name]} onChange={(value) => setDraft({ ...draft, [name]: value.replace(/^0+(?=\d)/, "") })} />)}
                                    </div>
                                </section>
                            </fieldset>
                        )}
                    </Modal.Body>
                    <Modal.Footer>
                        <Button variant="secondary" type="button" disabled={busy} onClick={closeEditor}>Cancel</Button>
                        <Button type="submit" disabled={busy}>{busy ? "Saving..." : editing ? "Save tier" : "Create tier"}</Button>
                    </Modal.Footer>
                </form>
            </Modal>
        </>
    );
}
