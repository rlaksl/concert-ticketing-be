const assert = require('node:assert/strict');
const fs = require('node:fs');
const path = require('node:path');
const test = require('node:test');
const vm = require('node:vm');

const source = fs.readFileSync(
    path.join(__dirname, '../../main/resources/static/js/seat-select.js'), 'utf8'
);

function createSeatPage() {
    const classes = new Set(['available']);
    const seat = {
        dataset: { version: '1', status: 'AVAILABLE', seatNo: '42' },
        textContent: '42',
        classList: {
            add: (...values) => values.forEach(value => classes.add(value)),
            remove: (...values) => values.forEach(value => classes.delete(value))
        }
    };
    const container = {};
    const selectionInfo = { style: { display: 'block' } };
    const reserveButton = { onclick: () => {} };
    const context = vm.createContext({
        seat,
        window: { addEventListener() {} },
        document: {
            querySelector: () => seat,
            getElementById: id => ({ seatContainer: container, selectionInfo, reserveBtn: reserveButton })[id]
        }
    });
    vm.runInContext(source, context);
    return { seat, classes, container, selectionInfo, reserveButton, run: expression => vm.runInContext(expression, context) };
}

test('an older cancellation does not overwrite a newer reservation', () => {
    const { seat, classes, run } = createSeatPage();
    run("handleSeatUpdate({seatId: 1, action: 'RESERVE', status: 'TEMPORARY', version: 3})");
    run("handleSeatUpdate({seatId: 1, action: 'CANCEL', status: 'AVAILABLE', version: 2})");
    assert.equal(seat.dataset.status, 'TEMPORARY');
    assert.equal(seat.dataset.version, '3');
    assert.equal(seat.textContent, '');
    assert.ok(classes.has('temporary'));
    assert.ok(!classes.has('available'));
});

test('an older HTTP snapshot does not overwrite a newer notification', () => {
    const { container, run } = createSeatPage();
    run("handleSeatUpdate({seatId: 1, action: 'CONFIRM', status: 'SOLD', version: 3})");
    run("renderSeats([{id: 1, seatNo: 42, price: 1000, status: 'AVAILABLE', version: 2}])");
    assert.match(container.innerHTML, /data-version="3"/);
    assert.match(container.innerHTML, /data-status="SOLD"/);
});

test('a committed reservation clears the local selection', () => {
    const { seat, selectionInfo, reserveButton, run } = createSeatPage();
    run("selectedSeat = seat");
    run("handleSeatUpdate({seatId: 1, action: 'RESERVE', status: 'TEMPORARY', version: 2})");
    assert.equal(seat.dataset.status, 'TEMPORARY');
    assert.equal(selectionInfo.style.display, 'none');
    assert.equal(reserveButton.onclick, null);
    assert.equal(run('selectedSeat'), null);
});
