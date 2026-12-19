package com.hyunwoo.musicplayer.data

/**
 * 재생목록 한 곡.
 *
 * @param uri SAF로 고른 파일의 content URI (문자열). persistable 권한을 받아 두므로 재실행 후에도 열 수 있다.
 * @param title 앱에서 보이는 제목. 사용자가 수정할 수 있고 원본 파일명은 바뀌지 않는다.
 * @param artist 파일 메타데이터의 아티스트 (없으면 빈 문자열)
 * @param durationMs 파일 메타데이터의 길이
 * @param artworkPath 추출한 앨범아트 이미지 파일 경로 (없으면 null)
 * @param lyrics 연결한 가사 전체 텍스트. 일반 텍스트가 기본이고, [mm:ss.xx] 시간 태그가 있으면 동기화 가사로 해석한다.
 */
data class Track(
    val uri: String,
    val title: String,
    val artist: String = "",
    val durationMs: Long = 0L,
    val artworkPath: String? = null,
    val lyrics: String? = null,
) {
    val id: String get() = uri
}
