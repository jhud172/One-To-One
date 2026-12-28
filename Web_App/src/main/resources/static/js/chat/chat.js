function getChatCopy(key, fallback, ...values) {
    const source = document.querySelector(`#chatLocalisation [data-chat-copy="${key}"]`)?.textContent?.trim() || fallback;
    return values.reduce((message, value, index) => message.replaceAll(`{${index}}`, value), source);
}

function initCharlieWidget(config) {
    const {
        panel, panelContent, clearBtn, form, input, body, sendBtn,
        normalTabBtn, notificationsToggle2, notificationsView, notifFilterAll, notifFilterUnread,
        notificationsUnreadCount, notificationsList, notificationsReadAll,
        inlineToast, proChatBtn, chatPlusAccessNotice, chatAttachImageBtn, chatComposerTools, chatComposerOptions, chatUseCameraBtn,
        chatUsePhotosBtn, chatCameraInput, chatPhotoInput, chatAttachmentPreviewTray,
        chatAttachmentCount, chatCharacterCount, clearInlineConfirm, clearInlineCancel, clearInlineConfirmBtn,
        chatMediaLightbox, chatMediaLightboxBackdrop, chatMediaLightboxClose, chatMediaLightboxImage,
        isAuthenticated, isPremium, csrfToken, csrfHeader,
        MAX_ATTACHMENTS, MAX_COMPOSER_HEIGHT, MAX_MESSAGE_LENGTH
    } = config;

    const state = {
        view: "chat",
        filter: "all",
        sending: false,
        pendingAttachments: [],
        loading: isAuthenticated
    };
    const overlayManager = window.OneToOneOverlay;
    const questions = document.getElementById("helpQuestions");
    const waiting = document.getElementById("chatWaiting");
    const canUseInbox = Boolean(isAuthenticated && notificationsToggle2 && notificationsView && notificationsList);
    const composerTooltipLabel = chatAttachImageBtn?.dataset?.tooltip || "";
    let lightboxReturnFocus = null;
    let clearConfirmReturnFocus = null;

    const setChatPlusAccessOpen = (open, options = {}) => {
        if (!chatPlusAccessNotice || !proChatBtn) return;
        const nextOpen = Boolean(open);
        chatPlusAccessNotice.classList.toggle("is-open", nextOpen);
        chatPlusAccessNotice.setAttribute("aria-hidden", String(!nextOpen));
        chatPlusAccessNotice.toggleAttribute("inert", !nextOpen);
        proChatBtn.setAttribute("aria-expanded", String(nextOpen));
        if (!nextOpen && options.restoreFocus) proChatBtn.focus();
    };

    const headers = (json = true) => {
        const next = {};
        if (json) next["Content-Type"] = "application/json";
        if (csrfToken) next[csrfHeader] = csrfToken;
        return next;
    };

    const createId = (prefix) => `${prefix}-${Date.now()}-${Math.random().toString(36).slice(2, 8)}`;
    const normalizeAttachment = (raw) => {
        if (!raw) return null;
        const url = raw.url || raw.previewUrl || raw.dataUrl || "";
        if (!url) return null;
        return {
            id: raw.id || createId("attachment"),
            url,
            fileName: raw.fileName || "image",
            contentType: raw.contentType || "image/jpeg"
        };
    };

    const normalizeMessage = (raw) => {
        if (!raw) return null;
        return {
            id: raw.id || createId("message"),
            who: raw.who === "me" ? "me" : "ai",
            text: typeof raw.text === "string" ? raw.text : "",
            attachments: Array.isArray(raw.attachments) ? raw.attachments.map(normalizeAttachment).filter(Boolean).slice(0, MAX_ATTACHMENTS) : [],
            navActions: Array.isArray(raw.navActions) ? raw.navActions : []
        };
    };

    const renderRichText = (text) => {
        const fragment = document.createDocumentFragment();
        const parts = String(text || "").trim().split(/(https?:\/\/[^\s]+)/gi);
        parts.forEach((part) => {
            if (!part) return;
            if (/^https?:\/\//i.test(part)) {
                const link = document.createElement("a");
                link.href = part;
                link.target = "_blank";
                link.rel = "noopener noreferrer";
                link.textContent = part;
                fragment.appendChild(link);
            } else {
                fragment.appendChild(document.createTextNode(part));
            }
        });
        return fragment;
    };

    const openLightbox = (url, label) => {
        if (!chatMediaLightbox || !chatMediaLightboxImage) return;
        lightboxReturnFocus = document.activeElement instanceof HTMLElement ? document.activeElement : null;
        overlayManager?.open("charlie-media", { group: "modal" });
        chatMediaLightboxImage.src = url;
        chatMediaLightboxImage.alt = label || getChatCopy("expandedAttachment", "Expanded chat attachment");
        chatMediaLightbox.classList.add("is-open");
        chatMediaLightbox.setAttribute("aria-hidden", "false");
        chatMediaLightbox.removeAttribute("inert");
        panel.setAttribute("inert", "");
        panel.dataset.chatLightboxInert = "true";
        window.requestAnimationFrame(() => chatMediaLightboxClose?.focus());
    };

    const closeLightbox = (options = {}) => {
        if (!chatMediaLightbox || !chatMediaLightboxImage) return;
        chatMediaLightbox.classList.remove("is-open");
        chatMediaLightbox.setAttribute("aria-hidden", "true");
        chatMediaLightbox.setAttribute("inert", "");
        chatMediaLightboxImage.removeAttribute("src");
        if (panel.dataset.chatLightboxInert === "true") {
            panel.removeAttribute("inert");
            delete panel.dataset.chatLightboxInert;
        }
        if (!options.fromOverlayManager) overlayManager?.release("charlie-media", { group: "modal" });
        if (options.restoreFocus !== false && lightboxReturnFocus?.isConnected) lightboxReturnFocus.focus();
        lightboxReturnFocus = null;
    };

    const buildGallery = (attachments, pending = false) => {
        if (!attachments?.length) return null;
        const gallery = document.createElement("div");
        gallery.className = pending ? "chat-pending-gallery" : "chat-attachment-gallery";
        attachments.forEach((attachment) => {
            const card = document.createElement(pending ? "div" : "button");
            card.className = pending ? "chat-pending-attachment-card" : "chat-attachment-card";
            if (!pending) {
                card.type = "button";
                card.addEventListener("click", () => openLightbox(attachment.url, attachment.fileName));
            }
            const image = document.createElement("img");
            image.src = attachment.url;
            image.alt = attachment.fileName || getChatCopy("attachedImage", "Attached image");
            image.className = pending ? "chat-pending-attachment-image" : "chat-attachment-image";
            card.appendChild(image);
            const meta = document.createElement("div");
            meta.className = pending ? "chat-pending-attachment-meta" : "chat-attachment-meta";
            const label = document.createElement("span");
            label.className = "chat-attachment-name";
            label.textContent = attachment.fileName || getChatCopy("image", "image");
            meta.appendChild(label);
            if (pending) {
                const remove = document.createElement("button");
                remove.type = "button";
                remove.className = "chat-pending-attachment-remove";
                remove.textContent = "X";
                remove.setAttribute("aria-label", getChatCopy("removeAttachment", "Remove attachment"));
                remove.addEventListener("click", () => {
                    state.pendingAttachments = state.pendingAttachments.filter((item) => item.id !== attachment.id);
                    renderPendingAttachments();
                    updateSendState();
                });
                card.appendChild(remove);
            } else {
                const expand = document.createElement("span");
                expand.className = "chat-attachment-expand";
                expand.textContent = getChatCopy("view", "View");
                meta.appendChild(expand);
            }
            card.appendChild(meta);
            gallery.appendChild(card);
        });
        return gallery;
    };

    const buildMessageElement = (message) => {
        const wrap = document.createElement("div");
        wrap.className = `chat-message-wrapper ${message.who === "me" ? "user" : "assistant"}`;
        const bubble = document.createElement("div");
        bubble.className = "chat-message-bubble";
        bubble.appendChild(renderRichText(message.text));
        wrap.appendChild(bubble);
        const gallery = buildGallery(message.attachments, false);
        if (gallery) wrap.appendChild(gallery);
        if (Array.isArray(message.navActions) && message.navActions.length) {
            const nav = document.createElement("div");
            nav.className = "chat-nav-actions";
            message.navActions.forEach((action) => {
                if (!action?.url || !/^\/(?![\/\\])/.test(action.url)) return;
                const link = document.createElement("a");
                link.href = action.url;
                link.className = "chat-nav-btn";
                link.textContent = action.label || getChatCopy("open", "Open");
                nav.appendChild(link);
            });
            if (nav.children.length) wrap.appendChild(nav);
        }
        return wrap;
    };

    // Server history is scoped to the current user. Never replay a shared browser cache.
    const renderHistory = (messages) => {
        const fragment = document.createDocumentFragment();
        for (const message of messages) {
            const normalized = normalizeMessage(message);
            if (normalized) fragment.appendChild(buildMessageElement(normalized));
        }
        body.replaceChildren(fragment);
        body.scrollTop = body.scrollHeight;
    };

    const appendMessage = (message) => {
        const normalized = normalizeMessage(message);
        if (!normalized) return;
        body.appendChild(buildMessageElement(normalized));
        body.scrollTop = body.scrollHeight;
    };

    const syncHeaderState = () => {
        const showingInbox = state.view === "inbox";
        if (clearBtn) {
            clearBtn.hidden = showingInbox;
            clearBtn.disabled = showingInbox || state.loading || state.sending || !body.childElementCount;
            clearBtn.setAttribute("aria-hidden", showingInbox ? "true" : "false");
            clearBtn.tabIndex = showingInbox ? -1 : 0;
        }
    };

    const setActiveView = (view) => {
        state.view = canUseInbox && view === "inbox" ? "inbox" : "chat";
        panelContent.dataset.view = state.view;
        normalTabBtn?.classList.toggle("active", state.view === "chat");
        notificationsToggle2?.classList.toggle("active", state.view === "inbox");
        normalTabBtn?.setAttribute("aria-pressed", state.view === "chat" ? "true" : "false");
        notificationsToggle2?.setAttribute("aria-pressed", state.view === "inbox" ? "true" : "false");
        if (state.view === "inbox") {
            closeComposerOptions();
            closeInlineClearConfirm({ restoreFocus: false });
        }
        syncHeaderState();
    };

    const setComposerOptionsOpen = (isOpen) => {
        chatComposerOptions?.classList.toggle("hidden", !isOpen);
        chatComposerOptions?.setAttribute("aria-hidden", isOpen ? "false" : "true");
        chatAttachImageBtn?.setAttribute("aria-expanded", isOpen ? "true" : "false");
        if (chatAttachImageBtn) {
            if (isOpen || window.matchMedia("(max-width: 640px)").matches) {
                chatAttachImageBtn.removeAttribute("data-tooltip");
            } else if (composerTooltipLabel) {
                chatAttachImageBtn.dataset.tooltip = composerTooltipLabel;
            }
        }
        panelContent.dataset.composerOpen = isOpen ? "true" : "false";
    };

    const closeComposerOptions = () => {
        setComposerOptionsOpen(false);
    };

    const toggleComposerOptions = () => {
        if (!chatComposerOptions || input.disabled || state.view !== "chat") return;
        const isOpen = !chatComposerOptions.classList.contains("hidden");
        setComposerOptionsOpen(isOpen ? false : true);
    };

    const openInlineClearConfirm = () => {
        if (!clearInlineConfirm) return;
        clearConfirmReturnFocus = document.activeElement instanceof HTMLElement
            ? document.activeElement
            : clearBtn;
        panelContent.dataset.clearConfirm = "true";
        clearInlineConfirm.classList.add("is-open");
        clearInlineConfirm.setAttribute("aria-hidden", "false");
        clearInlineConfirm.removeAttribute("inert");
        clearBtn?.setAttribute("aria-expanded", "true");
        window.requestAnimationFrame(() => clearInlineCancel?.focus());
    };

    const closeInlineClearConfirm = (options = {}) => {
        const wasOpen = clearInlineConfirm?.classList.contains("is-open");
        panelContent.dataset.clearConfirm = "false";
        clearInlineConfirm?.classList.remove("is-open");
        clearInlineConfirm?.setAttribute("aria-hidden", "true");
        clearInlineConfirm?.setAttribute("inert", "");
        clearBtn?.setAttribute("aria-expanded", "false");
        if (options.restoreFocus !== false && wasOpen && clearConfirmReturnFocus?.isConnected) {
            clearConfirmReturnFocus.focus();
        }
        clearConfirmReturnFocus = null;
    };

    const autoResizeInput = () => {
        input.style.height = "auto";
        input.style.height = `${Math.min(input.scrollHeight, MAX_COMPOSER_HEIGHT)}px`;
        input.style.overflowY = input.scrollHeight > MAX_COMPOSER_HEIGHT ? "auto" : "hidden";
    };

    const updateCharacterCount = () => {
        if (!chatCharacterCount) return input.value.length <= MAX_MESSAGE_LENGTH;
        const length = input.value.length;
        const remaining = MAX_MESSAGE_LENGTH - length;
        const isOver = remaining < 0;
        const isAtLimit = remaining === 0;
        const isNearLimit = !isAtLimit && !isOver && length >= Math.floor(MAX_MESSAGE_LENGTH * 0.8);

        chatCharacterCount.textContent = `${length.toLocaleString()} / ${MAX_MESSAGE_LENGTH.toLocaleString()}`;
        chatCharacterCount.classList.toggle("is-near-limit", isNearLimit);
        chatCharacterCount.classList.toggle("is-at-limit", isAtLimit);
        chatCharacterCount.classList.toggle("is-over-limit", isOver);
        chatCharacterCount.setAttribute("title", isOver
            ? getChatCopy("charactersOver", "{0} characters over the limit", Math.abs(remaining).toLocaleString())
            : getChatCopy("charactersRemaining", "{0} characters remaining", remaining.toLocaleString()));
        input.setAttribute("aria-invalid", isOver ? "true" : "false");
        return !isOver;
    };

    const updateSendState = () => {
        const hasText = input.value.trim().length > 0;
        const isWithinLimit = updateCharacterCount();
        syncHeaderState();
        questions.hidden = state.loading || body.hasChildNodes();
        waiting.hidden = !state.sending;
        questions.querySelectorAll("button").forEach(button => {
            button.disabled = state.sending || !!input.value.trim();
        });
        sendBtn.disabled = state.loading || state.sending || !isWithinLimit || (!hasText && !state.pendingAttachments.length);
    };

    overlayManager?.register("charlie-media", {
        group: "modal",
        close: (options) => closeLightbox({ ...options, fromOverlayManager: true })
    });

    const renderPendingAttachments = () => {
        if (!chatAttachmentPreviewTray) return;
        chatAttachmentPreviewTray.innerHTML = "";
        const gallery = buildGallery(state.pendingAttachments, true);
        if (gallery) {
            chatAttachmentPreviewTray.appendChild(gallery);
            chatAttachmentPreviewTray.classList.remove("hidden");
        } else {
            chatAttachmentPreviewTray.classList.add("hidden");
        }
        if (chatAttachmentCount) {
            chatAttachmentCount.textContent = state.pendingAttachments.length
                ? getChatCopy("photosCount", "{0} / {1} photos", state.pendingAttachments.length, MAX_ATTACHMENTS)
                : "";
            chatAttachmentCount.classList.toggle("hidden", !state.pendingAttachments.length);
        }
        autoResizeInput();
    };

    const readFileAsDataUrl = (file) => new Promise((resolve, reject) => {
        const reader = new FileReader();
        reader.onload = () => resolve(reader.result);
        reader.onerror = () => reject(reader.error);
        reader.readAsDataURL(file);
    });

    const createPreviewDataUrl = async (file) => {
        try {
            const objectUrl = URL.createObjectURL(file);
            const image = await new Promise((resolve, reject) => {
                const img = new Image();
                img.onload = () => resolve(img);
                img.onerror = reject;
                img.src = objectUrl;
            });
            const scale = Math.min(1, 1440 / Math.max(image.naturalWidth || 1, image.naturalHeight || 1));
            const width = Math.max(1, Math.round((image.naturalWidth || 1) * scale));
            const height = Math.max(1, Math.round((image.naturalHeight || 1) * scale));
            const canvas = document.createElement("canvas");
            canvas.width = width;
            canvas.height = height;
            canvas.getContext("2d").drawImage(image, 0, 0, width, height);
            URL.revokeObjectURL(objectUrl);
            return canvas.toDataURL(file.type === "image/png" ? "image/png" : "image/jpeg", file.type === "image/png" ? undefined : 0.82);
        } catch (_) {
            return readFileAsDataUrl(file);
        }
    };

    const prepareAttachment = async (file) => ({
        id: createId("pending"),
        file,
        fileName: file.name || "image",
        contentType: file.type || "image/jpeg",
        url: await createPreviewDataUrl(file)
    });

    const showInlineMessage = (message, tone = "default") => {
        if (!inlineToast) return;
        inlineToast.textContent = message;
        inlineToast.classList.toggle("chat-inline-toast-warning", tone === "warning");
        inlineToast.classList.toggle("chat-inline-toast-success", tone === "success");
        inlineToast.classList.remove("hidden");
        clearTimeout(showInlineMessage.timerId);
        showInlineMessage.timerId = setTimeout(() => inlineToast.classList.add("hidden"), 2800);
    };

    const setUnread = (count) => {
        const hasUnread = count > 0;
        if (notificationsUnreadCount) {
            notificationsUnreadCount.textContent = hasUnread ? (count > 99 ? "99+" : `${count}`) : "";
            notificationsUnreadCount.classList.toggle("hidden", !hasUnread);
            notificationsUnreadCount.classList.toggle("inline-flex", hasUnread);
        }
        document.querySelectorAll(".nav-notification-badge").forEach((badge) => {
            badge.textContent = hasUnread ? (count > 99 ? "99+" : `${count}`) : "";
            badge.classList.toggle("hidden", !hasUnread);
            badge.classList.toggle("inline-flex", hasUnread);
        });
    };

    const refreshUnread = async () => {
        if (!isAuthenticated) return;
        try {
            const response = await fetch("/api/notifications/unread-count");
            if (!response.ok) return;
            const data = await response.json();
            setUnread(Number(data?.count || 0));
        } catch (_) {
            // ignore
        }
    };

    const updateNotifications = async url => {
        try {
            const result = await fetch(url, { method: "POST", headers: headers(false), redirect: "error" });
            if (!result.ok) throw new Error();
            await Promise.all([loadNotifications(), refreshUnread()]);
        } catch {
            showInlineMessage(getChatCopy("error", "Please try again."), "warning");
        }
    };

    const loadNotifications = async () => {
        if (!canUseInbox) return;
        try {
            const response = await fetch("/api/notifications?limit=20");
            if (!response.ok) throw new Error();
            let items = await response.json();
            notificationsList.innerHTML = "";
            if (!Array.isArray(items)) throw new Error();
            if (state.filter === "unread") {
                items = items.filter((item) => !item.readAt && !item.dismissedAt);
            }
            if (!items.length) {
                const empty = document.createElement("div");
                empty.className = "rounded-xl border border-dashed border-slate-200 bg-slate-50 px-3 py-6 text-center text-xs text-slate-500 dark:border-slate-800 dark:bg-slate-900/40 dark:text-slate-400";
                empty.textContent = state.filter === "unread"
                    ? getChatCopy("noUnread", "No unread notifications.")
                    : getChatCopy("noNotifications", "No notifications yet.");
                notificationsList.appendChild(empty);
                return;
            }
            items.forEach((item) => {
                const row = document.createElement("div");
                row.className = `group rounded-xl border p-3 shadow-sm transition-all ${!item.readAt && !item.dismissedAt ? "border-emerald-500/30 bg-emerald-500/5 dark:bg-emerald-500/10" : "border-slate-200 bg-slate-50/60 dark:border-slate-800 dark:bg-slate-900/60"}`;
                row.innerHTML = `<div class="flex items-start justify-between gap-2"><div class="text-xs font-semibold text-slate-600 dark:text-slate-300"></div><button type="button" class="text-[11px] font-semibold text-slate-400"></button></div><div class="mt-1.5 text-sm leading-snug text-slate-700 dark:text-slate-200"></div>`;
                row.querySelector(".text-xs").textContent = item.title || getChatCopy("notification", "Notification");
                row.querySelector("button").textContent = getChatCopy("dismiss", "Dismiss");
                row.querySelector(".mt-1\\.5").textContent = item.message || "";
                row.querySelector("button")?.addEventListener("click", async (event) => {
                    event.stopPropagation();
                    await updateNotifications(`/api/notifications/${item.id}/dismiss`);
                });
                notificationsList.appendChild(row);
            });
        } catch (_) {
            notificationsList.textContent = getChatCopy("error", "Please try again.");
        }
    };

    const handleFilesSelected = async (files) => {
        const candidates = Array.from(files || []).filter((file) => file?.type?.startsWith("image/"));
        const availableSlots = MAX_ATTACHMENTS - state.pendingAttachments.length;
        if (availableSlots <= 0) {
            showInlineMessage(getChatCopy("photoLimit", "You can attach up to 5 photos per message."), "warning");
            return;
        }
        const selected = candidates.slice(0, availableSlots);
        if (candidates.length > availableSlots) {
            showInlineMessage(getChatCopy("photosKept", "Only the first 5 photos were kept for this message."), "warning");
        }
        for (const file of selected) {
            state.pendingAttachments.push(await prepareAttachment(file));
        }
        renderPendingAttachments();
        updateSendState();
        closeComposerOptions();
    };

    const uploadAttachments = async (queuedAttachments) => {
        if (!queuedAttachments.length || !isAuthenticated) return [];
        const formData = new FormData();
        queuedAttachments.forEach((attachment) => attachment.file && formData.append("files", attachment.file));
        const nextHeaders = {};
        if (csrfToken) nextHeaders[csrfHeader] = csrfToken;
        const response = await fetch("/chat/attachments", { method: "POST", headers: nextHeaders, body: formData });
        const data = await response.json().catch(() => ({}));
        if (!response.ok) throw new Error(data?.error || getChatCopy("uploadUnavailable", "Unable to upload chat images right now."));
        return Array.isArray(data?.attachments) ? data.attachments.map(normalizeAttachment).filter(Boolean) : [];
    };

    const fetchHistory = async () => {
        if (!isAuthenticated) return;
        body.setAttribute("aria-busy", "true");
        body.textContent = getChatCopy("loading", "Loading...");
        try {
            const response = await fetch("/chat/history", { cache: "no-store" });
            if (!response.ok) throw new Error();
            const data = await response.json();
            if (!Array.isArray(data)) throw new Error();
            renderHistory(data);
        } catch {
            body.textContent = getChatCopy("error", "Please try again.");
        } finally {
            state.loading = false;
            body.removeAttribute("aria-busy");
            updateSendState();
        }
    };

    const resetComposer = () => {
        input.value = "";
        input.style.height = "auto";
        chatCameraInput && (chatCameraInput.value = "");
        chatPhotoInput && (chatPhotoInput.value = "");
        state.pendingAttachments = [];
        renderPendingAttachments();
        updateSendState();
    };

    const submitMessage = async (event) => {
        event.preventDefault();
        if (state.loading || state.sending || event.isComposing) return;
        if (input.value.length > MAX_MESSAGE_LENGTH) {
            const excess = input.value.length - MAX_MESSAGE_LENGTH;
            showInlineMessage(getChatCopy("messageOverLimit", "Your message is {0} characters over the {1} character limit.", excess.toLocaleString(), MAX_MESSAGE_LENGTH.toLocaleString()), "warning");
            updateSendState();
            input.focus();
            return;
        }
        const text = input.value.trim();
        const queuedAttachments = state.pendingAttachments.slice();
        if (!text && !queuedAttachments.length) {
            showInlineMessage(getChatCopy("addBeforeSending", "Add a message or photo before sending."), "warning");
            updateSendState();
            return;
        }
        state.sending = true;
        updateSendState();
        input.readOnly = true;
        if (chatUseCameraBtn) chatUseCameraBtn.disabled = true;
        form.setAttribute("aria-busy", "true");
        try {
            const attachments = await uploadAttachments(queuedAttachments);
            const response = await fetch(isAuthenticated ? "/chat/api" : "/chat/ask", {
                method: "POST",
                headers: headers(true),
                redirect: "error",
                body: JSON.stringify({
                    message: text,
                    attachments
                })
            });
            const data = await response.json().catch(() => ({}));
            if (!response.ok || !data?.reply) {
                showInlineMessage(data?.reply || getChatCopy("charlieUnavailable", "Charlie is unavailable right now."), "warning");
                return;
            }
            resetComposer();
            if (!body.childElementCount) body.replaceChildren();
            appendMessage({ who: "me", text, attachments: queuedAttachments, navActions: [] });
            appendMessage({ who: "ai", text: data.reply, attachments: [], navActions: Array.isArray(data?.navActions) ? data.navActions : [] });
        } catch {
            showInlineMessage(getChatCopy("charlieUnavailable", "Charlie is unavailable right now."), "warning");
        } finally {
            input.readOnly = false;
            if (chatUseCameraBtn) chatUseCameraBtn.disabled = false;
            form.removeAttribute("aria-busy");
            state.sending = false;
            updateSendState();
        }
    };

    clearBtn.addEventListener("click", openInlineClearConfirm);
    clearInlineCancel?.addEventListener("click", () => closeInlineClearConfirm({ restoreFocus: true }));
    clearInlineConfirmBtn?.addEventListener("click", async () => {
        closeInlineClearConfirm();
        state.loading = true;
        updateSendState();
        try {
            if (isAuthenticated) {
                const result = await fetch("/chat/clear", { method: "POST", headers: headers(false) });
                if (!result.ok || !(await result.json()).ok) throw new Error();
            }
            renderHistory([]);
            showInlineMessage(getChatCopy("historyCleared", "Chat history cleared."), "success");
        } catch {
            showInlineMessage(getChatCopy("error", "Please try again."), "warning");
        } finally {
            state.loading = false;
            updateSendState();
            input.focus();
        }
    });
    normalTabBtn?.addEventListener("click", () => {
        setChatPlusAccessOpen(false);
        setActiveView("chat");
    });
    notificationsToggle2?.addEventListener("click", async () => {
        setChatPlusAccessOpen(false);
        setActiveView("inbox");
        await Promise.all([loadNotifications(), refreshUnread()]);
    });
    proChatBtn?.addEventListener("click", (event) => {
        const locked = proChatBtn.getAttribute("data-locked") === "true" || !isPremium;
        if (!locked) {
            window.location.href = "/chat";
            return;
        }

        event.preventDefault();
        const isOpen = proChatBtn.getAttribute("aria-expanded") === "true";
        setChatPlusAccessOpen(!isOpen);
    });
    chatAttachImageBtn?.addEventListener("click", (event) => {
        event.preventDefault();
        toggleComposerOptions();
    });
    chatUseCameraBtn?.addEventListener("click", () => {
        closeComposerOptions();
        chatCameraInput?.click();
    });
    chatUsePhotosBtn?.addEventListener("click", () => {
        closeComposerOptions();
        chatPhotoInput?.click();
    });
    const handleFileInputChange = async (event) => {
        const fileInput = event.currentTarget;
        try {
            await handleFilesSelected(fileInput.files);
        } finally {
            // Allow choosing the same image again after it has been removed.
            fileInput.value = "";
        }
    };
    chatCameraInput?.addEventListener("change", handleFileInputChange);
    chatPhotoInput?.addEventListener("change", handleFileInputChange);
    chatMediaLightboxBackdrop?.addEventListener("click", closeLightbox);
    chatMediaLightboxClose?.addEventListener("click", closeLightbox);
    notifFilterAll?.addEventListener("click", async () => { state.filter = "all"; notifFilterAll.classList.add("active"); notifFilterUnread?.classList.remove("active"); await loadNotifications(); });
    notifFilterUnread?.addEventListener("click", async () => { state.filter = "unread"; notifFilterUnread.classList.add("active"); notifFilterAll?.classList.remove("active"); await loadNotifications(); });
    notificationsReadAll?.addEventListener("click", () => updateNotifications("/api/notifications/read-all"));
    questions.addEventListener("click", event => {
        const suggestion = event.target.closest("button");
        if (!suggestion || state.sending || input.value.trim()) return;
        input.value = suggestion.textContent.trim();
        input.focus();
        autoResizeInput();
        updateSendState();
    });
    form.addEventListener("submit", submitMessage);
    input.addEventListener("input", () => { autoResizeInput(); updateSendState(); });
    input.addEventListener("keydown", (event) => { if (event.key === "Enter" && !event.shiftKey && !event.isComposing) { event.preventDefault(); form.requestSubmit(); } });
    document.addEventListener("click", (event) => {
        if (!chatComposerTools?.contains(event.target)) closeComposerOptions();
        if (chatPlusAccessNotice?.classList.contains("is-open")
            && !chatPlusAccessNotice.contains(event.target)
            && !proChatBtn?.contains(event.target)) {
            setChatPlusAccessOpen(false);
        }
    });
    document.addEventListener("keydown", (event) => {
        if (event.key !== "Escape") return;
        if (chatMediaLightbox?.classList.contains("is-open")) closeLightbox();
        else if (clearInlineConfirm?.classList.contains("is-open")) closeInlineClearConfirm({ restoreFocus: true });
        else if (chatPlusAccessNotice?.classList.contains("is-open")) setChatPlusAccessOpen(false, { restoreFocus: true });
    });

    setActiveView("chat");
    setChatPlusAccessOpen(false);
    closeComposerOptions();
    autoResizeInput();
    renderPendingAttachments();
    updateSendState();
    if (isAuthenticated) {
        refreshUnread();
        fetchHistory();
    }
    window.addEventListener("pagehide", () => {
        // Neither drafts nor messages should be visible when a shared browser restores a page.
        body.replaceChildren();
        input.value = "";
        notificationsList?.replaceChildren();
        chatAttachmentPreviewTray?.replaceChildren();
        chatMediaLightboxImage?.removeAttribute("src");
    });
    window.addEventListener("pageshow", event => {
        if (event.persisted) window.location.reload();
    });
}

document.addEventListener("DOMContentLoaded", () => {
    const root = document.getElementById("chatWidget");
    if (!root || root.dataset.chatInitialized === "true") return;
    root.dataset.chatInitialized = "true";

    const panel = document.getElementById("chatPanel");
    const panelContent = document.getElementById("chatPanelContent");
    const clearBtn = document.getElementById("chatClear");
    const form = document.getElementById("chatForm");
    const input = document.getElementById("chatInput");
    const body = document.getElementById("chatBody");
    const sendBtn = document.getElementById("chatSend");
    const normalTabBtn = document.getElementById("chatTabNormal");
    const notificationsToggle2 = document.getElementById("chatNotificationsToggle2");
    const notifFilterAll = document.getElementById("chatNotifFilterAll");
    const notifFilterUnread = document.getElementById("chatNotifFilterUnread");
    const notificationsUnreadCount = document.getElementById("chatNotificationsUnreadCount");
    const notificationsView = document.getElementById("chatNotificationsView");
    const notificationsList = document.getElementById("chatNotificationsList");
    const notificationsReadAll = document.getElementById("chatNotificationsReadAll");
    const inlineToast = document.getElementById("chatInlineToast");
    const proChatBtn = document.getElementById("chatProChatBtn");
    const chatPlusAccessNotice = document.getElementById("chatPlusAccessNotice");
    const chatAttachImageBtn = document.getElementById("chatAttachImageBtn");
    const chatComposerTools = document.getElementById("chatComposerTools");
    const chatComposerOptions = document.getElementById("chatComposerOptions");
    const chatUseCameraBtn = document.getElementById("chatUseCameraBtn");
    const chatUsePhotosBtn = document.getElementById("chatUsePhotosBtn");
    const chatCameraInput = document.getElementById("chatCameraInput");
    const chatPhotoInput = document.getElementById("chatPhotoInput");
    const chatAttachmentPreviewTray = document.getElementById("chatAttachmentPreviewTray");
    const chatAttachmentCount = document.getElementById("chatAttachmentCount");
    const chatCharacterCount = document.getElementById("chatCharacterCount");
    const clearInlineConfirm = document.getElementById("chatInlineClearConfirm");
    const clearInlineCancel = document.getElementById("chatClearCancel");
    const clearInlineConfirmBtn = document.getElementById("chatClearConfirm");
    const chatMediaLightbox = document.getElementById("chatMediaLightbox");
    const chatMediaLightboxBackdrop = document.getElementById("chatMediaLightboxBackdrop");
    const chatMediaLightboxClose = document.getElementById("chatMediaLightboxClose");
    const chatMediaLightboxImage = document.getElementById("chatMediaLightboxImage");

    if (!panel || !panelContent || !clearBtn || !form || !input || !body || !sendBtn) return;

    const authMarker = document.getElementById("chatAuth");
    const isAuthenticated = authMarker?.dataset?.authenticated === "true";
    const isPremium = root?.dataset?.premium === "true";
    const csrfToken = document.getElementById("chat_csrf")?.value || null;
    const csrfHeader = document.getElementById("chat_csrf_header")?.value || "X-CSRF-TOKEN";

    const MAX_ATTACHMENTS = 5;
    const MAX_COMPOSER_HEIGHT = 160;
    const MAX_MESSAGE_LENGTH = 1600;
    initCharlieWidget({
        panel, panelContent, clearBtn, form, input, body, sendBtn,
        normalTabBtn, notificationsToggle2, notificationsView, notifFilterAll, notifFilterUnread,
        notificationsUnreadCount, notificationsList, notificationsReadAll,
        inlineToast, proChatBtn, chatPlusAccessNotice, chatAttachImageBtn, chatComposerTools, chatComposerOptions, chatUseCameraBtn,
        chatUsePhotosBtn, chatCameraInput, chatPhotoInput, chatAttachmentPreviewTray,
        chatAttachmentCount, chatCharacterCount, clearInlineConfirm, clearInlineCancel, clearInlineConfirmBtn,
        chatMediaLightbox, chatMediaLightboxBackdrop, chatMediaLightboxClose, chatMediaLightboxImage,
        isAuthenticated, isPremium, csrfToken, csrfHeader,
        MAX_ATTACHMENTS, MAX_COMPOSER_HEIGHT, MAX_MESSAGE_LENGTH
    });
});
