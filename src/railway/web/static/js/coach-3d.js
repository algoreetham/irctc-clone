/**
 * Photorealistic First-Person 3D LHB Coach Walk-Through Engine (inside #coach-layout-modal)
 * Loads sculpted glTF 2.0 (.glb) coach bays built with curved LHB roof coves, beveled
 * textured upholstery, sinusoidal pleated curtains, brushed steel ladders, recessed windows,
 * and PBR RoomEnvironment reflections + ACESFilmicToneMapping.
 */

let coach3dRenderer = null;
let coach3dScene = null;
let coach3dCamera = null;
let coach3dAnimId = null;
let coach3dSeatMeshes = [];
let coach3dFans = [];
let coach3dSceneryPillars = [];
let coach3dCurrentBay = 1;
let coach3dMaxBays = 9;
let coach3dTargetZ = 0.78;
let coach3dCurrentZ = 0.78;
let coach3dYaw = 0.56;
let coach3dPitch = -0.08;
let coach3dDragging = false;
let coach3dDownX = 0;
let coach3dDownY = 0;
let coach3dMovedDist = 0;
let coach3dActiveMeta = { trainNumber: '', coachId: '', classCode: '3A', isUnreserved: false };
let coach3dRenderToken = 0;

const coach3dGlbCache = {};
const BAY_LENGTH_M = 2.24;
const GLB_ASSET_VERSION = '4';

function isRowPairedCoach(classCode, isUnreserved) {
    return isUnreserved || classCode === 'CC' || classCode === 'EC' || classCode === '2S';
}

function getGlbUrlForClass(classCode, isUnreserved) {
    let base = '/assets/models/lhb_cc.glb';
    if (isUnreserved || classCode === '2S') base = '/assets/models/lhb_gs.glb';
    else if (classCode === '1A') base = '/assets/models/lhb_1a.glb';
    else if (classCode === '2A') base = '/assets/models/lhb_2a.glb';
    else if (classCode === '3A' || classCode === '3E') base = '/assets/models/lhb_3a.glb';
    else if (classCode === 'SL') base = '/assets/models/lhb_sl.glb';
    return `${base}?v=${GLB_ASSET_VERSION}`;
}

function getCoach3dSpecLabel(classCode, isUnreserved) {
    if (isUnreserved) return 'GS GENERAL UNRESERVED • OPEN BARRED WINDOWS • WALK-IN ONLY';
    switch (classCode) {
        case '1A': return '1A FIRST AC • PRIVATE CABIN + CORRIDOR DOOR + PLUSH CURTAINS + SEALED WINDOW';
        case '2A': return '2A SECOND AC • DRAPED PRIVACY CURTAINS + SEALED AC WINDOWS';
        case '3A':
        case '3E': return `${classCode} AC 3-TIER • SEALED TINTED AC WINDOWS + LED COVE`;
        case 'CC':
        case 'EC': return `${classCode} AC CHAIR CAR • SEALED PANORAMIC AC WINDOWS`;
        case 'SL': return 'SL SLEEPER CLASS • OPEN BARRED WINDOWS + OVERHEAD FANS';
        default: return '2S SITTING • OPEN BARRED WINDOWS';
    }
}

function disposeCoach3d() {
    if (coach3dAnimId) {
        cancelAnimationFrame(coach3dAnimId);
        coach3dAnimId = null;
    }
    coach3dSeatMeshes = [];
    coach3dFans = [];
    coach3dSceneryPillars = [];
}

function loadCachedGlb(url) {
    if (coach3dGlbCache[url]) return coach3dGlbCache[url];
    coach3dGlbCache[url] = new Promise((resolve, reject) => {
        if (!window.THREE_GLTFLoader) {
            reject(new Error('GLTFLoader not ready'));
            return;
        }
        const loader = new window.THREE_GLTFLoader();
        loader.load(url, (gltf) => resolve(gltf.scene), undefined, reject);
    });
    return coach3dGlbCache[url];
}

function renderCoach3dScene(layout, trainNumber, pickedSet, isUnreserved) {
    const canvas = document.getElementById('coach-3d-canvas');
    const viewport = document.getElementById('coach-3d-viewport');
    const specBadge = document.getElementById('coach-3d-spec-badge');
    if (!canvas || !viewport) return;

    const classCode = layout.classCode || '3A';
    coach3dActiveMeta = { trainNumber, coachId: layout.coachId, classCode, isUnreserved };
    if (specBadge) specBadge.textContent = getCoach3dSpecLabel(classCode, isUnreserved);

    // Wait briefly if ES module THREE bootstrapper is still resolving
    if (!window.THREE || !window.THREE_GLTFLoader) {
        drawCoach2dFallback(canvas, viewport, layout, isUnreserved, 'Loading sculpted 3D GLB model...');
        window.addEventListener('three-ready', () => {
            renderCoach3dScene(layout, trainNumber, pickedSet, isUnreserved);
        }, { once: true });
        return;
    }

    const token = ++coach3dRenderToken;
    const seats = layout.seats || [];
    const pairedRows = isRowPairedCoach(classCode, isUnreserved);
    const maxRawBay = seats.reduce((m, s) => Math.max(m, Number(s.bayNumber) || 1), 1);
    const maxBay = pairedRows ? Math.ceil(maxRawBay / 2) : maxRawBay;
    coach3dMaxBays = maxBay;
    coach3dCurrentBay = 1;
    coach3dCurrentZ = 0.78;
    coach3dTargetZ = 0.78;

    disposeCoach3d();

    const width = Math.max(320, viewport.clientWidth || 540);
    const height = Math.max(280, viewport.clientHeight || 370);

    coach3dRenderer = new THREE.WebGLRenderer({ canvas, antialias: true, powerPreference: 'high-performance' });
    coach3dRenderer.setPixelRatio(Math.min(window.devicePixelRatio || 1, 2));
    coach3dRenderer.setSize(width, height, false);
    coach3dRenderer.toneMapping = THREE.ACESFilmicToneMapping;
    coach3dRenderer.toneMappingExposure = 1.16;
    if (THREE.SRGBColorSpace) coach3dRenderer.outputColorSpace = THREE.SRGBColorSpace;
    coach3dRenderer.shadowMap.enabled = true;
    coach3dRenderer.shadowMap.type = THREE.PCFSoftShadowMap;

    coach3dScene = new THREE.Scene();
    const isOpenAir = (isUnreserved || classCode === 'SL' || classCode === '2S');
    coach3dScene.background = new THREE.Color(isOpenAir ? 0x26384d : 0x0e1522);
    coach3dScene.fog = new THREE.Fog(coach3dScene.background.getHex(), 9, 28);

    if (window.THREE_RoomEnvironment) {
        const pmrem = new THREE.PMREMGenerator(coach3dRenderer);
        coach3dScene.environment = pmrem.fromScene(new window.THREE_RoomEnvironment(), 0.04).texture;
        pmrem.dispose();
    }

    coach3dCamera = new THREE.PerspectiveCamera(62, width / height, 0.08, 60);
    const isChair = (classCode === 'CC' || classCode === 'EC' || classCode === '2S');
    const aisleX = isUnreserved ? 0.20 : (isChair ? 0.0 : (classCode === '1A' ? 0.34 : 0.54));
    coach3dYaw = isChair ? 0.0 : 0.65;
    coach3dPitch = -0.10;
    coach3dCamera.position.set(aisleX, 1.44, coach3dCurrentZ);

    // Architectural studio + warm train cabin lighting
    const isWarmLuxury = (classCode === '1A' || classCode === '2A');
    const ambLight = new THREE.AmbientLight(isWarmLuxury ? 0xfff0dc : 0xeaf4ff, isOpenAir ? 0.78 : 0.56);
    coach3dScene.add(ambLight);

    const sunDir = new THREE.DirectionalLight(isOpenAir ? 0xf8fafc : 0xcce3ff, isOpenAir ? 1.5 : 1.0);
    sunDir.position.set(-4.5, 2.8, 1.8);
    coach3dScene.add(sunDir);

    // Exterior scenic corridor outside train windows
    const totalLen = (maxBay + 1) * BAY_LENGTH_M;
    const skyGeo = new THREE.PlaneGeometry(1, totalLen + 20);
    const skyMat = new THREE.MeshBasicMaterial({ color: isOpenAir ? 0x6ea6dc : 0x32587e, side: THREE.DoubleSide });
    [-3.4, 3.4].forEach(sx => {
        const plane = new THREE.Mesh(skyGeo, skyMat);
        plane.rotation.y = Math.PI / 2;
        plane.position.set(sx, 1.6, -totalLen / 2 + 2);
        coach3dScene.add(plane);
    });

    const pillarGeo = new THREE.BoxGeometry(0.14, 3.8, 0.14);
    const pillarMat = new THREE.MeshStandardMaterial({ color: 0x3b4d66, roughness: 0.7 });
    for (let i = 0; i < 14; i++) {
        const p = new THREE.Mesh(pillarGeo, pillarMat);
        p.position.set(-2.6, 1.6, 4 - i * 3.8);
        coach3dScene.add(p);
        coach3dSceneryPillars.push(p);
    }

    const bayLights = Math.min(maxBay, 4);
    for (let lb = 0; lb < bayLights; lb++) {
        const pt = new THREE.PointLight(classCode === '1A' ? 0xffdfb3 : 0xfff2de, 1.9, 8.5, 1.4);
        pt.position.set(0.0, 2.38, -lb * BAY_LENGTH_M);
        if (lb === 0) pt.castShadow = true;
        coach3dScene.add(pt);
    }

    const glbUrl = getGlbUrlForClass(classCode, isUnreserved);
    const bays = {};
    seats.forEach(s => {
        const rawBay = Number(s.bayNumber) || 1;
        const b = pairedRows ? Math.ceil(rawBay / 2) : rawBay;
        bays[b] = bays[b] || [];
        bays[b].push(s);
    });

    loadCachedGlb(glbUrl).then((templateScene) => {
        if (token !== coach3dRenderToken || !coach3dScene) return;

        for (let b = 1; b <= maxBay; b++) {
            const zCenter = -(b - 1) * BAY_LENGTH_M;
            const bayClone = templateScene.clone(true);
            bayClone.position.set(0, 0, zCenter);

            // Wire animated ceiling fans and ensure cloned interactive cushions have per-seat materials
            const bayNodesByName = {};
            bayClone.traverse((obj) => {
                if (obj.name === 'CeilingFan_Spin') {
                    coach3dFans.push(obj);
                }
                if (obj.name && (obj.name.startsWith('Berth_') || obj.name.startsWith('Chair_') || obj.name.startsWith('Bench_'))) {
                    bayNodesByName[obj.name] = obj;
                }
                if (obj.isMesh) {
                    obj.castShadow = true;
                    obj.receiveShadow = true;
                }
            });

            coach3dScene.add(bayClone);
            bindBaySeatsToGlbNodes(b, bays[b] || [], bayNodesByName, classCode, layout.coachId, pickedSet, isUnreserved);
        }

        bindCoach3dInteractions(canvas);
        updateCoach3dCameraHud(aisleX);
        animateCoach3d(aisleX);
    }).catch((err) => {
        console.warn('[Coach3D] Failed to load GLB model:', err);
        drawCoach2dFallback(canvas, viewport, layout, isUnreserved, '3D GLB model unavailable offline');
    });
}

function mapSeatsToSlotNames(baySeats, classCode, isUnreserved) {
    const map = {};
    if (isUnreserved || classCode === '2S') {
        const benches = ['Bench_Left_Front', 'Bench_Left_Rear', 'Bench_Right_Front', 'Bench_Right_Rear'];
        const rows = {};
        baySeats.forEach(s => {
            const r = Number(s.bayNumber) || 1;
            rows[r] = rows[r] || [];
            rows[r].push(s);
        });
        const sortedRows = Object.keys(rows).sort((a, b) => Number(a) - Number(b));
        sortedRows.forEach((rKey, idx) => {
            const rowSeats = rows[rKey];
            if (idx === 0) {
                if (rowSeats[0]) map['Bench_Left_Front'] = rowSeats[0];
                if (rowSeats[rowSeats.length - 1]) map['Bench_Right_Front'] = rowSeats[rowSeats.length - 1];
            } else {
                if (rowSeats[0]) map['Bench_Left_Rear'] = rowSeats[0];
                if (rowSeats[rowSeats.length - 1]) map['Bench_Right_Rear'] = rowSeats[rowSeats.length - 1];
            }
        });
        benches.forEach((bName, i) => {
            if (!map[bName] && baySeats[i]) map[bName] = baySeats[i];
        });
        return map;
    }
    const isChair = (classCode === 'CC' || classCode === 'EC');
    if (isChair) {
        const rows = {};
        baySeats.forEach(s => {
            const r = Number(s.bayNumber) || 1;
            rows[r] = rows[r] || [];
            rows[r].push(s);
        });
        const sortedRows = Object.keys(rows).sort((a, b) => Number(a) - Number(b));
        sortedRows.forEach((rKey, rIdx) => {
            if (rIdx > 1) return;
            rows[rKey].forEach((s, cIdx) => {
                const colSlot = (classCode === 'EC' && cIdx >= 2) ? cIdx + 1 : cIdx;
                if (colSlot < 5) map[`Chair_R${rIdx}_C${colSlot}`] = s;
            });
        });
        return map;
    }

    const sideSeats = baySeats.filter(s => s.berthCode === 'SL' || s.berthCode === 'SU');
    const mainSeats = baySeats.filter(s => s.berthCode !== 'SL' && s.berthCode !== 'SU');
    const half = Math.ceil(mainSeats.length / 2);

    mainSeats.forEach((s, idx) => {
        const prefix = idx < half ? 'Berth_F_' : 'Berth_R_';
        let code = s.berthCode || 'LB';
        if (code === 'WS' || code === 'AS') code = 'LB';
        if (code === 'MS') code = 'MB';
        const slot = prefix + code;
        if (!map[slot]) map[slot] = s;
    });

    sideSeats.forEach(s => {
        const slot = s.berthCode === 'SU' ? 'Berth_SU' : 'Berth_SL';
        if (!map[slot]) map[slot] = s;
    });
    return map;
}

function getBerthVisualStyle(seat, seatLabel, pickedSet, isUnreserved) {
    // Keep sculpted upholstery realistic: status shown via tasteful tint + crisp glowing status strip!
    if (isUnreserved) {
        return { tintHex: 0xcbd5e1, emissiveHex: 0x0f172a, emissiveInt: 0.04, badgeHex: 0x64748b };
    }
    if (pickedSet && pickedSet.has(seatLabel)) {
        return { tintHex: 0xffb380, emissiveHex: 0xf4721e, emissiveInt: 0.55, badgeHex: 0xf4721e };
    }
    if (seat.booked) {
        return { tintHex: 0x6b7280, emissiveHex: 0x111827, emissiveInt: 0.02, badgeHex: 0x475569 };
    }
    if (seat.quota === 'SS' || seat.quota === 'HP') {
        return { tintHex: 0xe9d5ff, emissiveHex: 0x7e22ce, emissiveInt: 0.24, badgeHex: 0xa855f7 };
    }
    // Vacant seat: rich authentic leatherette texture + crisp emerald available glow trim
    return { tintHex: 0xf8fffc, emissiveHex: 0x047857, emissiveInt: 0.16, badgeHex: 0x10b981 };
}

function bindBaySeatsToGlbNodes(bayNum, baySeats, nodesByName, classCode, coachId, pickedSet, isUnreserved) {
    const slotToSeat = mapSeatsToSlotNames(baySeats, classCode, isUnreserved);

    Object.entries(nodesByName).forEach(([slotName, nodeOrMesh]) => {
        const seat = slotToSeat[slotName];
        if (!seat) return;

        // Multi-primitive nodes (mattress + white pillow / armrests) become a THREE.Group; target the primary upholstery mesh!
        let cushionMesh = nodeOrMesh;
        if (!nodeOrMesh.isMesh && nodeOrMesh.children && nodeOrMesh.children.length > 0) {
            cushionMesh = nodeOrMesh.children.find(c => c.isMesh && c.material && c.material.name && c.material.name.startsWith('Mat_')) || nodeOrMesh.children[0];
        }
        if (!cushionMesh || !cushionMesh.isMesh) return;

        cushionMesh.material = cushionMesh.material ? cushionMesh.material.clone() : new THREE.MeshStandardMaterial({ color: 0xffffff, roughness: 0.58 });

        const seatLabel = `${coachId}-${seat.seatNumber} (${seat.berthCode})`;
        const style = getBerthVisualStyle(seat, seatLabel, pickedSet, isUnreserved);
        applyMaterialVisualStyle(cushionMesh, style);

        // Add glowing aisle status piping bar on cushion edge so availability pops cleanly
        if (slotName.startsWith('Bench_')) {
            cushionMesh.userData = {
                seatLabel, seatNumber: seat.seatNumber, berthName: 'Unreserved Bench',
                bayNumber: bayNum, booked: false, isUnreserved: true, seatObj: seat
            };
            coach3dSeatMeshes.push(cushionMesh);
            return;
        }
        const isChair = slotName.startsWith('Chair_');
        const stripGeo = isChair ? new THREE.BoxGeometry(0.32, 0.024, 0.03) : new THREE.BoxGeometry(0.032, 0.036, 0.44);
        const stripMat = new THREE.MeshBasicMaterial({ color: style.badgeHex });
        const strip = new THREE.Mesh(stripGeo, stripMat);
        if (slotName === 'Berth_SL' || slotName === 'Berth_SU') {
            strip.position.set(-0.29, 0.055, 0);
        } else if (isChair) {
            strip.position.set(0, 0.78, -0.11);
        } else {
            strip.position.set(0.68, 0.055, 0);
        }
        nodeOrMesh.add(strip);

        cushionMesh.userData = {
            seatLabel,
            seatNumber: seat.seatNumber,
            berthName: seat.berthName,
            bayNumber: bayNum,
            booked: !!seat.booked,
            isUnreserved: !!isUnreserved,
            seatObj: seat,
            statusStrip: stripMat
        };
        coach3dSeatMeshes.push(cushionMesh);
    });
}

function applyMaterialVisualStyle(mesh, style) {
    const mat = mesh.material;
    if (!mat) return;
    if (mat.color) mat.color.setHex(style.tintHex);
    if (mat.emissive) {
        mat.emissive.setHex(style.emissiveHex);
        mat.emissiveIntensity = style.emissiveInt;
    }
    if (mesh.userData && mesh.userData.statusStrip) {
        mesh.userData.statusStrip.color.setHex(style.badgeHex);
    }
}

function refreshCoach3dSelectionColors(pickedSet) {
    coach3dSeatMeshes.forEach(mesh => {
        const ud = mesh.userData;
        if (!ud || !ud.seatObj) return;
        const style = getBerthVisualStyle(ud.seatObj, ud.seatLabel, pickedSet, ud.isUnreserved);
        applyMaterialVisualStyle(mesh, style);
    });
}

function focusCoach3dOnBay(bayNumber, seatNum) {
    const pairedRows = isRowPairedCoach(coach3dActiveMeta.classCode, coach3dActiveMeta.isUnreserved);
    const rawBay = Number(bayNumber) || 1;
    const visualBay = (seatNum && pairedRows) ? Math.ceil(rawBay / 2) : rawBay;
    const bay = Math.max(1, Math.min(coach3dMaxBays, visualBay));
    coach3dCurrentBay = bay;
    coach3dTargetZ = -(bay - 1) * BAY_LENGTH_M + 0.78;
    const lbl = document.getElementById('coach-3d-cam-label');
    if (lbl) {
        lbl.textContent = seatNum
            ? `Standing at Bay ${bay} (Seat #${seatNum}) — Drag to look at window & berths`
            : `Standing in Bay ${bay} of ${coach3dMaxBays} • Drag to look around`;
    }
}

function stepCoach3dBay(delta) {
    focusCoach3dOnBay(coach3dCurrentBay + delta, null);
}

function updateCoach3dCameraHud() {
    const lbl = document.getElementById('coach-3d-cam-label');
    if (lbl) {
        lbl.textContent = `Standing at Bay ${coach3dCurrentBay} of ${coach3dMaxBays} • Drag to inspect interior`;
    }
}

function bindCoach3dInteractions(canvas) {
    if (canvas.dataset.bound3d === '1') return;
    canvas.dataset.bound3d = '1';

    canvas.addEventListener('pointerdown', (e) => {
        coach3dDragging = true;
        coach3dDownX = e.clientX;
        coach3dDownY = e.clientY;
        coach3dMovedDist = 0;
    });

    window.addEventListener('pointermove', (e) => {
        if (!coach3dDragging) return;
        const dx = e.clientX - coach3dDownX;
        const dy = e.clientY - coach3dDownY;
        coach3dMovedDist += Math.hypot(dx, dy);
        coach3dYaw = Math.max(-1.65, Math.min(1.85, coach3dYaw - dx * 0.0045));
        coach3dPitch = Math.max(-0.55, Math.min(0.45, coach3dPitch - dy * 0.0035));
        coach3dDownX = e.clientX;
        coach3dDownY = e.clientY;
    });

    window.addEventListener('pointerup', (e) => {
        if (!coach3dDragging) return;
        coach3dDragging = false;
        if (coach3dMovedDist < 6 && window.THREE && coach3dCamera && coach3dRenderer) {
            handleCoach3dCanvasClick(e, canvas);
        }
    });
}

function handleCoach3dCanvasClick(e, canvas) {
    const rect = canvas.getBoundingClientRect();
    const mouse = new THREE.Vector2(
        ((e.clientX - rect.left) / rect.width) * 2 - 1,
        -((e.clientY - rect.top) / rect.height) * 2 + 1
    );
    const raycaster = new THREE.Raycaster();
    raycaster.setFromCamera(mouse, coach3dCamera);
    const hits = raycaster.intersectObjects(coach3dSeatMeshes, true);
    if (!hits || hits.length === 0) return;

    let hitObj = hits[0].object;
    while (hitObj && (!hitObj.userData || !hitObj.userData.seatLabel)) {
        hitObj = hitObj.parent;
    }
    const ud = hitObj ? hitObj.userData : null;
    if (!ud) return;

    if (ud.isUnreserved) {
        showToast('Unreserved General Coach (GS): Open walk-in seating — individual seats cannot be booked.', 'error');
        return;
    }
    if (ud.booked) {
        showToast(`Seat ${ud.seatLabel} is already booked.`, 'error');
        return;
    }

    focusCoach3dOnBay(ud.bayNumber, ud.seatNumber);
    const btnMatch = document.querySelector(`#coach-bay-grid button[data-seat-label="${CSS.escape(ud.seatLabel)}"]`);
    if (typeof toggleCoachSeat === 'function') {
        toggleCoachSeat(coach3dActiveMeta.trainNumber, ud.seatLabel, btnMatch);
        if (btnMatch) btnMatch.scrollIntoView({ behavior: 'smooth', block: 'center' });
    }
}

function animateCoach3d(aisleX) {
    const loop = () => {
        const modal = document.getElementById('coach-layout-modal');
        if (!modal || modal.classList.contains('hidden')) {
            coach3dAnimId = null;
            return;
        }
        coach3dAnimId = requestAnimationFrame(loop);

        coach3dCurrentZ += (coach3dTargetZ - coach3dCurrentZ) * 0.1;
        coach3dCamera.position.set(aisleX, 1.44, coach3dCurrentZ);
        coach3dCamera.rotation.order = 'YXZ';
        coach3dCamera.rotation.y = coach3dYaw;
        coach3dCamera.rotation.x = coach3dPitch;

        coach3dFans.forEach(fan => { fan.rotation.y += 0.14; });
        coach3dSceneryPillars.forEach(p => {
            p.position.z += 0.18;
            if (p.position.z > 6) p.position.z -= 52;
        });

        coach3dRenderer.render(coach3dScene, coach3dCamera);
    };
    coach3dAnimId = requestAnimationFrame(loop);
}

function drawCoach2dFallback(canvas, viewport, layout, isUnreserved, statusMsg) {
    const w = Math.max(360, viewport.clientWidth || 500);
    const h = 340;
    canvas.width = w;
    canvas.height = h;
    const ctx = canvas.getContext('2d');
    if (!ctx) return;
    ctx.fillStyle = '#0e1522';
    ctx.fillRect(0, 0, w, h);
    ctx.strokeStyle = '#E9D9CA';
    ctx.strokeRect(40, 30, w - 80, h - 60);
    ctx.fillStyle = '#E9D9CA';
    ctx.font = 'bold 14px Inter, sans-serif';
    ctx.textAlign = 'center';
    ctx.fillText(statusMsg || `3D Studio (${layout.coachId} - ${layout.classCode})`, w / 2, 155);
    ctx.font = '12px Inter, sans-serif';
    ctx.fillStyle = '#c9bfae';
    ctx.fillText(getCoach3dSpecLabel(layout.classCode, isUnreserved), w / 2, 185);
}
