package kr.echoturtle.monolithicapp.engagement.application;

import kr.echoturtle.monolithicapp.engagement.domain.Participation;

record ParticipationApplyResult(Participation participation, boolean created) {
}
