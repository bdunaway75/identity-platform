import { useEffect, useState } from "react";
import type { FormEvent } from "react";

import Modal from "react-bootstrap/Modal";
import Button from "../../../shared/components/Button";
import TextInput from "../../../shared/components/TextInput";
import { Checkbox } from "@mantine/core";
import { createTier, fetchAdminTiers, synchronizeTiers, updateTier } from "../services/tiers";
import { createPlatformUserTier } from "../../subscriptions/types/PlatformUserTierDto";
import type { PlatformUserTierDto, PlatformUserTierResponse } from "../../subscriptions/types/PlatformUserTierDto";
import "../../subscriptions/styles/Subscriptions.css";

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
    const [draft, setDraft] = useState<PlatformUserTierDto | null>(null);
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
        if (!draft.name.trim() || numberFields.some(({ name }) =>
            !Number.isInteger(draft[name]) || draft[name] < 0)) {
            setEditError("Enter a name and nonnegative whole numbers for the price and limits.");
            return;
        }
        setBusy(true);
        setEditError("");
        setError("");
        setMessage("");
        try {
            const saved = editing ? await updateTier(editing.id, draft) : await createTier(draft);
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
        <div className="admin-tiers">
            <section className="client-card sunset-surface" aria-labelledby="admin-tiers-title">
                <div className="client-card-header">
                    <div id="admin-tiers-title" className="client-card-kicker">Subscription tiers</div>
                </div>
                <div className="client-card-contents">
                    {error && <TierMessage message={error} error />}
                    {message && <TierMessage message={message} />}
                    {loading ? <p role="status">Loading tiers...</p> : (
                        sortedTiers.length === 0 ? <p>No subscription tiers have been added.</p> :
                        <div className="subscriptions-tier-grid">
                            {sortedTiers.map((tier) => (
                                <article className="subscriptions-tier-card admin-tier-card sunset-surface" key={tier.id}>
                                    <div className="subscriptions-tier-top">
                                        <div>
                                            <div className="admin-tier-name-row">
                                                <h3 className="subscriptions-tier-name">{tier.name}</h3>
                                                <span className="admin-tier-status" data-active={tier.active}>
                                                    {tier.active ? "Active" : "Inactive"}
                                                </span>
                                            </div>
                                            <div className="subscriptions-tier-price">
                                                {new Intl.NumberFormat("en-US", { style: "currency", currency: "USD", maximumFractionDigits: 0 }).format(tier.price)}/mo
                                            </div>
                                        </div>
                                        <p className="subscriptions-tier-description">{tier.description}</p>
                                    </div>
                                    <div className="subscriptions-tier-limits">
                                        {limitFields.map(({ name, label }) => (
                                            <div className="subscriptions-tier-limit-row" key={name}>
                                                <span className="subscriptions-tier-limit-label">{label}</span>
                                                <span className="subscriptions-tier-limit-value">{tier[name].toLocaleString()}</span>
                                            </div>
                                        ))}
                                    </div>
                                    <div className="admin-tier-stripe-status">
                                        {tier.baseTier && "Base tier · "}{tier.stripePriceId ? "Linked to Stripe" : "Not yet synchronized"}
                                    </div>
                                    <Button variant="secondary" disabled={busy} onClick={() => editTier(tier)}>
                                        Edit
                                    </Button>
                                </article>
                            ))}
                        </div>
                    )}
                </div>
            </section>
            <div className="client-actions admin-tier-actions">
                <Button variant="secondary" disabled={busy} onClick={addTier}>Add tier</Button>
                <Button disabled={busy || loading} onClick={synchronize}>
                    {busy && !draft ? "Synchronizing..." : "Synchronize with Stripe"}
                </Button>
            </div>
            <Modal show={editorOpen} onHide={closeEditor} onExited={resetEditor} centered contentClassName="admin-tier-editor" aria-labelledby="tier-editor-title">
                <form onSubmit={saveTier}>
                    <Modal.Header closeButton={!busy}>
                        <Modal.Title id="tier-editor-title" className="client-card-kicker">{editing ? "Edit tier" : "Add tier"}</Modal.Title>
                    </Modal.Header>
                    <Modal.Body>
                        {editError && <TierMessage message={editError} error />}
                        {draft && (
                            <fieldset className="admin-tier-fields" disabled={busy}>
                                <label className="client-checkbox">
                                    <Checkbox checked={draft.active}
                                        onChange={(event) => setDraft({ ...draft, active: event.currentTarget.checked })} />
                                    <div>
                                        <div className="client-checkbox-label">Active</div>
                                        <div className="client-checkbox-description">Available for new subscriptions after synchronizing with Stripe.</div>
                                    </div>
                                </label>
                                <label className="client-checkbox">
                                    <Checkbox checked={draft.baseTier}
                                        onChange={(event) => setDraft({ ...draft, baseTier: event.currentTarget.checked })} />
                                    <div>
                                        <div className="client-checkbox-label">Base tier</div>
                                        <div className="client-checkbox-description">Assigned when an account has no active subscription. Selecting this replaces the current base tier.</div>
                                    </div>
                                </label>
                                <TextInput label="Name" value={draft.name} onChange={(name) => setDraft({ ...draft, name })} />
                                <TextInput label="Description" value={draft.description ?? ""} onChange={(description) => setDraft({ ...draft, description })} />
                                {numberFields.map(({ name, label }) => (
                                    <TextInput key={name} label={label} type="number" min={0} step={1}
                                        value={draft[name]} onChange={(value) => setDraft({ ...draft, [name]: Number(value) })} />
                                ))}
                            </fieldset>
                        )}
                    </Modal.Body>
                    <Modal.Footer>
                        <div className="client-actions admin-tier-modal-actions">
                            <Button variant="secondary" type="button" disabled={busy} onClick={closeEditor}>Cancel</Button>
                            <Button type="submit" disabled={busy}>{busy ? "Saving..." : editing ? "Save tier" : "Create tier"}</Button>
                        </div>
                    </Modal.Footer>
                </form>
            </Modal>
        </div>
    );
}