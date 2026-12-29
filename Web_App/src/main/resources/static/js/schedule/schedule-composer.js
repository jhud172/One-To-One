(() => {
    'use strict';
    const form = document.getElementById('schedule-composer-form');
    if (!form) return;
    const rows = form.querySelector('[data-composer-rows]');
    const undo = form.querySelector('[data-composer-undo]');
    const status = form.querySelector('[data-composer-status]');
    const history = [];
    const add = form.querySelector('[name="editAction"][value="add"]');
    const openDrawer = form.querySelector('[data-open-drawer]');
    const drawer = form.querySelector('#composer-drawer');
    const workout = form.querySelector('#composer-add-workout');
    const day = form.querySelector('#composer-add-day');
    const type = form.querySelector('#composer-type');
    const cycle = form.querySelector('#composer-cycle');
    const steps = form.querySelectorAll('[data-cycle-step]');
    const targets = [...drawer.querySelectorAll('[data-day]')];
    let customCount = cycle.value;

    function updateStructure() {
        const custom = type.value === 'CUSTOM';
        cycle.readOnly = !custom;
        if (!custom) cycle.value = type.value === 'DAILY' ? '1' : '7';
        else if (cycle.validity.valid && cycle.value) customCount = cycle.value;
        steps.forEach(button => {
            button.hidden = !custom;
            button.disabled = button.dataset.cycleStep === '1' ? cycle.valueAsNumber >= Number(cycle.max) : cycle.valueAsNumber <= Number(cycle.min);
        });
        const count = cycle.validity.valid && cycle.value ? cycle.valueAsNumber : 0;
        const previousDay = day.value;
        day.replaceChildren();
        targets.forEach((button, index) => {
            button.hidden = index >= count;
            button.textContent = type.value === 'WEEKLY' && index < 7 ? button.dataset.weekday : button.dataset.day;
            if (!button.hidden) day.add(new Option(button.textContent, button.value));
        });
        if (Number(previousDay) <= count && previousDay) day.value = previousDay;
        rows.querySelectorAll('[data-day-select]').forEach(select => {
            [...select.options].forEach(option => {
                const target = targets[Number(option.value) - 1];
                if (target) option.textContent = target.textContent;
            });
        });
        add.disabled = !workout.options.length || !count || rows.children.length >= 100;
        openDrawer.disabled = add.disabled;
    }
    type.addEventListener('change', () => {
        if (type.value === 'CUSTOM') cycle.value = customCount;
        updateStructure();
    });
    cycle.addEventListener('input', updateStructure);
    steps.forEach(button => button.addEventListener('click', () => {
        if (button.dataset.cycleStep === '1') cycle.stepUp();
        else cycle.stepDown();
        updateStructure();
    }));
    updateStructure();

    if (workout.options.length && drawer.showModal && form.requestSubmit) {
        const search = drawer.querySelector('#composer-search');
        const list = drawer.querySelector('[data-drawer-workouts]');
        const empty = drawer.querySelector('[data-drawer-empty]');
        const choices = [...workout.options].map(option => {
            const button = document.createElement('button');
            button.type = 'button';
            button.value = option.value;
            button.textContent = option.textContent;
            button.dir = 'auto';
            button.draggable = true;
            list.append(button);
            return button;
        });
        let selected;
        let dragging;
        function select(choice) {
            selected = choice;
            choices.forEach(item => item.setAttribute('aria-pressed', String(item === selected)));
            targets.forEach(button => { button.disabled = !selected; });
        }
        function filter() {
            const query = search.value.trim().toLocaleLowerCase();
            choices.forEach(item => { item.hidden = !item.textContent.toLocaleLowerCase().includes(query); });
            const visible = choices.filter(item => !item.hidden);
            empty.hidden = !!visible.length;
            select(visible.length === 1 ? visible[0] : null);
        }
        function place(button) {
            if (!selected || button.hidden || add.disabled) return;
            day.value = button.value;
            workout.value = selected.value;
            drawer.close();
            // Use the same unsaved draft operation as the keyboard-friendly form.
            form.requestSubmit(add);
        }
        openDrawer.hidden = false;
        openDrawer.addEventListener('click', () => {
            search.value = '';
            filter();
            drawer.showModal();
            drawer.scrollTop = 0;
            search.focus();
        });
        drawer.querySelector('[data-drawer-close]').addEventListener('click', () => drawer.close());
        drawer.addEventListener('click', event => {
            if (event.target !== drawer) return;
            const box = drawer.getBoundingClientRect();
            if (event.clientX < box.left || event.clientX > box.right || event.clientY < box.top || event.clientY > box.bottom) drawer.close();
        });
        search.addEventListener('input', filter);
        search.addEventListener('keydown', event => {
            if (event.key === 'Escape') {
                event.preventDefault();
                drawer.close();
            } else if (event.key === 'Enter') {
                event.preventDefault();
                choices.find(item => !item.hidden)?.focus();
            }
        });
        choices.forEach(item => {
            item.addEventListener('click', () => select(item));
            item.addEventListener('dragstart', event => {
                dragging = item;
                select(item);
                event.dataTransfer.effectAllowed = 'copy';
                event.dataTransfer.setData('text/plain', item.value);
            });
        });
        function clearDrag() {
            dragging = null;
            targets.forEach(button => button.classList.remove('is-drop-target'));
        }
        drawer.addEventListener('dragend', clearDrag);
        drawer.addEventListener('close', clearDrag);
        targets.forEach(button => {
            button.addEventListener('click', () => place(button));
            button.addEventListener('dragover', event => {
                if (!dragging) return;
                event.preventDefault();
                event.dataTransfer.dropEffect = 'copy';
                button.classList.add('is-drop-target');
            });
            button.addEventListener('dragleave', () => button.classList.remove('is-drop-target'));
            button.addEventListener('drop', event => {
                event.preventDefault();
                if (dragging === selected) place(button);
                clearDrag();
            });
        });
    }
    function refresh() {
        const items = [...rows.children];
        items.forEach((row, index) => {
            row.querySelector('[data-row-index]').textContent = String(index + 1);
            for (const field of ['day', 'workout']) {
                const id = `composer-${field}-${index}`;
                row.querySelector(`[data-${field}-select]`).id = id;
                row.querySelector(`[data-${field}-label]`).htmlFor = id;
            }
            row.querySelectorAll('[data-row-command]').forEach(button => {
                const command = button.dataset.rowCommand;
                button.value = `${command}:${index}`;
                button.setAttribute('aria-label', `${button.textContent.trim()}: ${row.querySelector('[data-row-heading]').textContent}`);
                button.disabled = command === 'up' ? index === 0 : command === 'down' ? index === items.length - 1 : false;
            });
        });
        updateStructure();
        undo.hidden = history.length === 0;
        const empty = form.querySelector('[data-composer-empty]');
        if (empty) empty.hidden = items.length !== 0;
        status.textContent = status.dataset.message;
    }
    function snapshot() {
        // Select values are properties, so explicitly retain them in cloned rows.
        history.push([...rows.children].map(row => {
            const clone = row.cloneNode(true);
            row.querySelectorAll('select').forEach((select, index) => { clone.querySelectorAll('select')[index].value = select.value; });
            return clone;
        }));
        if (history.length > 20) history.shift();
    }
    form.addEventListener('click', event => {
        const button = event.target.closest('[data-row-command]');
        if (!button || button.disabled) return;
        event.preventDefault();
        const row = button.closest('.schedule-placement');
        const index = [...rows.children].indexOf(row);
        snapshot();
        if (button.dataset.rowCommand === 'up') rows.insertBefore(row, row.previousElementSibling);
        else if (button.dataset.rowCommand === 'down') rows.insertBefore(row.nextElementSibling, row);
        else row.remove();
        refresh();
        const target = row.isConnected ? row : rows.children[Math.min(index, rows.children.length - 1)];
        if (target) { target.classList.add('is-changed'); target.querySelector('[data-row-heading]').focus(); }
        else document.getElementById('composer-add-day').focus();
    });
    undo.addEventListener('click', () => {
        const previous = history.pop();
        if (!previous) return;
        rows.replaceChildren(...previous);
        refresh();
        const heading = rows.querySelector('[data-row-heading]');
        if (heading) heading.focus();
    });
    form.addEventListener('change', event => {
        const select = event.target.closest('[data-workout-select]');
        if (select) {
            select.closest('.schedule-placement').querySelector('[data-row-heading]').textContent = select.selectedOptions[0].textContent;
            refresh();
        }
    });
})();
