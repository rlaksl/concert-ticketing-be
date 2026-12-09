window.onload = function () {
  updateNav();
  loadConcertDetail();
};

// URL에서 콘서트 ID 추출
function getConcertId() {
  const params = new URLSearchParams(window.location.search);
  return params.get('id');
}

// 공연 상세 + 일정 로드
async function loadConcertDetail() {
  const concertId = getConcertId();

  if (!concertId) {
    alert('잘못된 접근입니다.');
    location.href = '/main.html';
    return;
  }

  try {
    // 공연 정보 로드
    const concertRes = await fetch(`/api/concerts/${concertId}`);
    if (!concertRes.ok) throw new Error('공연 정보를 불러오지 못했습니다.');
    const concert = await concertRes.json();

    renderConcertInfo(concert);
    loadBookingLinks(concertId);

    // 일정 목록 로드
    const scheduleRes = await fetch(`/api/concerts/${concertId}/schedules`);
    if (!scheduleRes.ok) throw new Error('일정을 불러오지 못했습니다.');
    const schedules = await scheduleRes.json();

    const listContainer = document.getElementById('scheduleList');

    if (schedules.length === 0) {
      listContainer.innerHTML = '<p class="message">등록된 일정이 없습니다.</p>';
      return;
    }

    listContainer.innerHTML = schedules.map(schedule => {
      const concertDate = new Date(schedule.concertAt);
      const bookingDate = new Date(schedule.bookingAvailableAt);
      const now = new Date();
      const isAvailable = now >= bookingDate;

      return `
                <div class="schedule-card">
                    <div>
                        <p class="date-info">${formatDate(concertDate)}</p>
                        <p class="seat-info">총 ${schedule.totalSeats.toLocaleString()}석</p>
                    </div>
                    <button class="btn-reserve" 
                            onclick="handleReserveClick(${schedule.id})"
                            ${!isAvailable ? 'disabled' : ''}>
                        ${isAvailable ? '예매하기' : formatOpenDate(bookingDate) + ' 오픈 예정'}
                    </button>
                </div>
            `;
    }).join('');

  } catch (error) {
    console.error(error);
    document.getElementById('concertInfo').innerHTML =
        '<p class="message">공연 정보를 불러오는 중 오류가 발생했습니다.</p>';
  }
}

// 날짜 포맷
function formatDate(date) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');
  const hours = String(date.getHours()).padStart(2, '0');
  const minutes = String(date.getMinutes()).padStart(2, '0');
  return `${year}.${month}.${day} ${hours}:${minutes}`;
}

// 오픈 날짜 포맷
function formatOpenDate(date) {
  const year = date.getFullYear();
  const month = String(date.getMonth() + 1).padStart(2, '0');
  const day = String(date.getDate()).padStart(2, '0');

  let hours = date.getHours();
  const period = hours < 12 ? '오전' : '오후';
  if (hours > 12) hours -= 12;
  if (hours === 0) hours = 12;

  return `${year}.${month}.${day} ${period} ${hours}시`;
}

async function handleReserveClick(scheduleId) {
  // 로그인 확인
  const accessToken = localStorage.getItem('accessToken');
  if (!accessToken) {
    alert('로그인이 필요합니다.');
    location.href = '/login.html';
    return;
  }

  try {
    // 대기열 등록 API 호출
    const response = await fetch('/api/queue/enter', {
      method: 'POST',
      headers: {
        'Content-Type': 'application/json',
        'Authorization': 'Bearer ' + accessToken
      },
      body: JSON.stringify({scheduleId: scheduleId})
    });

    if (response.status === 401) {
      alert('로그인이 만료되었습니다.');
      location.href = '/login.html';
      return;
    }

    if (!response.ok) {
      const error = await response.json();
      throw new Error(error.message || '대기열 등록 실패');
    }

    const data = await response.json();

    // READY 상태 → 바로 좌석 선택 페이지로
    if (data.status === 'READY') {
      localStorage.setItem('entryToken_' + scheduleId, data.entryToken);
      location.href = `/seat-select.html?scheduleId=${scheduleId}`;
      return;
    }

    // WAITING 상태 → 대기열 페이지로
    location.href = `/queue.html?scheduleId=${scheduleId}`;

  } catch (error) {
    console.error(error);
    alert(error.message || '예매 처리 중 오류가 발생했습니다.');
  }
}

// 공연 정보 표시 (외부 데이터는 textContent로만 넣는다)
function renderConcertInfo(concert) {
  const info = document.getElementById('concertInfo');

  const title = document.createElement('h1');
  title.textContent = concert.title;
  info.replaceChildren(title);

  const details = [
    ['artist', concert.artist],
    ['venue', concert.venue],
    ['period', formatPeriod(concert.startDate, concert.endDate)],
    ['genre', concert.genre]
  ];

  details.forEach(([className, value]) => {
    if (!value) return;
    const line = document.createElement('p');
    line.className = className;
    line.textContent = value;
    info.appendChild(line);
  });
}

// 공연 기간 문자열 (하루 공연이면 날짜 하나만)
function formatPeriod(startDate, endDate) {
  if (startDate && endDate && startDate !== endDate) {
    return `${startDate} ~ ${endDate}`;
  }
  return startDate || endDate || '';
}

// 공식 예매처 로드 (실패해도 공연 정보와 체험 회차는 그대로 보여 준다)
async function loadBookingLinks(concertId) {
  try {
    const response = await fetch(`/api/concerts/${concertId}/booking-links`);
    if (!response.ok) throw new Error('예매처를 불러오지 못했습니다.');
    const links = await response.json();
    renderBookingLinks(links);
  } catch (error) {
    console.error(error);
  }
}

// 예매처가 있을 때만 영역을 보여 준다 (외부 데이터는 textContent로만 넣는다)
function renderBookingLinks(links) {
  const webLinks = links.filter(link => isWebUrl(link.url));
  if (webLinks.length === 0) return;

  const list = document.getElementById('bookingLinkList');
  list.replaceChildren(...webLinks.map(createBookingLink));
  document.getElementById('bookingLinks').hidden = false;
}

function createBookingLink(link) {
  const anchor = document.createElement('a');
  anchor.className = 'btn-official';
  anchor.href = link.url;
  anchor.target = '_blank';
  anchor.rel = 'noopener noreferrer';
  anchor.textContent = `${link.name} 바로가기`;
  return anchor;
}

// 서버에서도 거르지만, href에 javascript: 등이 들어가지 않도록 화면에서 한 번 더 확인한다
function isWebUrl(url) {
  return typeof url === 'string' && /^https?:\/\//i.test(url);
}
