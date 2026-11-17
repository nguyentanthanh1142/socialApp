import React, { useState, useRef, useEffect } from 'react';
import ReactCrop, { centerCrop, makeAspectCrop } from 'react-image-crop';
import 'react-image-crop/dist/ReactCrop.css';
import { Dialog, DialogTitle, DialogContent, DialogActions, Button, Box, Typography } from '@mui/material';

const DEFAULT_CROP = { unit: '%', x: 5, y: 5, width: 90, height: 90 };

function centerAspectCrop(mediaWidth, mediaHeight, aspect) {
    return centerCrop(
        makeAspectCrop({ unit: '%', width: 90 }, aspect, mediaWidth, mediaHeight),
        mediaWidth,
        mediaHeight,
    );
}

// Đổi crop % -> px theo kích thước ảnh đang hiển thị
function percentToPixelCrop(c, width, height) {
    return {
        unit: 'px',
        x: (c.x / 100) * width,
        y: (c.y / 100) * height,
        width: (c.width / 100) * width,
        height: (c.height / 100) * height,
    };
}

export default function ImageCropModal({ imageSrc, aspectRate, isOpen, onClose, onCropComplete, defaultCrop }) {
    const [crop, setCrop] = useState();
    const [completedCrop, setCompletedCrop] = useState(null);
    const [percentCrop, setPercentCrop] = useState(null);
    const imgRef = useRef(null);

    // Reset khi đóng modal để lần mở sau không dính crop cũ
    useEffect(() => {
        if (!isOpen) {
            setCrop(undefined);
            setCompletedCrop(null);
            setPercentCrop(null);
        }
    }, [isOpen]);

    function onImageLoad(e) {
        const { width, height } = e.currentTarget;

        let initial;
        if (defaultCrop && defaultCrop.unit === '%') {
            initial = defaultCrop; // vùng crop trước đó (đơn vị %)
        } else if (aspectRate) {
            initial = centerAspectCrop(width, height, aspectRate);
        } else {
            initial = DEFAULT_CROP;
        }

        setCrop(initial);
        setPercentCrop(initial);
        // Có sẵn completedCrop để bấm Lưu được ngay mà không cần kéo
        setCompletedCrop(percentToPixelCrop(initial, width, height));
    }

    const handleSave = async () => {
        if (!completedCrop || !imgRef.current) return;

        const image = imgRef.current;
        const canvas = document.createElement('canvas');
        const scaleX = image.naturalWidth / image.width;
        const scaleY = image.naturalHeight / image.height;

        const actualWidth = completedCrop.width * scaleX;
        const actualHeight = completedCrop.height * scaleY;

        const MIN_EXPORT_SIZE = 400;
        canvas.width = Math.max(actualWidth, MIN_EXPORT_SIZE);
        canvas.height = Math.max(actualHeight, MIN_EXPORT_SIZE);

        const ctx = canvas.getContext('2d');
        ctx.imageSmoothingEnabled = true;
        ctx.imageSmoothingQuality = 'high';

        ctx.drawImage(
            image,
            completedCrop.x * scaleX,
            completedCrop.y * scaleY,
            actualWidth,
            actualHeight,
            0,
            0,
            canvas.width,
            canvas.height,
        );

        canvas.toBlob((blob) => {
            if (!blob) {
                console.error('Canvas is empty');
                return;
            }
            const croppedFile = new File([blob], 'cropped-image.jpg', { type: 'image/jpeg' });

            // Trả về crop theo % để mở lại đúng vùng ở mọi kích thước hiển thị
            onCropComplete(croppedFile, percentCrop);
            onClose();
        }, 'image/jpeg', 0.95);
    };

    return (
        <Dialog open={isOpen} onClose={onClose} maxWidth="sm" fullWidth>
            <DialogTitle>
                <Typography variant="h6" component="div" sx={{ fontWeight: 600 }}>
                    Chỉnh sửa ảnh
                </Typography>
            </DialogTitle>

            <DialogContent dividers>
                <Box sx={{ display: 'flex', justifyContent: 'center', maxHeight: '60vh', overflow: 'hidden' }}>
                    <ReactCrop
                        crop={crop}
                        onChange={(pixelCrop, pctCrop) => {
                            setCrop(pctCrop); // dùng % làm state chính
                        }}
                        onComplete={(pixelCrop, pctCrop) => {
                            setCompletedCrop(pixelCrop);
                            setPercentCrop(pctCrop);
                        }}
                        aspect={aspectRate}
                    >
                        <img
                            ref={imgRef}
                            src={imageSrc}
                            alt="Crop me"
                            crossOrigin="anonymous"
                            onLoad={onImageLoad}
                            style={{ maxHeight: '50vh', display: 'block', maxWidth: '100%' }}
                        />
                    </ReactCrop>
                </Box>
            </DialogContent>

            <DialogActions sx={{ px: 3, py: 2 }}>
                <Button onClick={onClose} variant="outlined" color="inherit">
                    Hủy
                </Button>
                <Button onClick={handleSave} variant="contained" color="primary">
                    Lưu & Tải lên
                </Button>
            </DialogActions>
        </Dialog>
    );
}